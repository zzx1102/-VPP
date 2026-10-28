package com.ruoyi.system.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.VppControlScheme;
import com.ruoyi.system.domain.VppControlPlan;
import com.ruoyi.system.domain.VppControlPlanItem;
import com.ruoyi.system.domain.VppDevice;
import com.ruoyi.system.domain.VppGovDemand;
import com.ruoyi.system.domain.VppKbAdviceItem;
import com.ruoyi.system.domain.VppKbArticle;
import com.ruoyi.system.domain.VppMeter;
import com.ruoyi.system.mapper.VppControlMapper;
import com.ruoyi.system.mapper.VppDeviceMapper;
import com.ruoyi.system.mapper.VppKbMapper;
import com.ruoyi.system.mapper.VppMeterMapper;
import com.ruoyi.system.mapper.VppSchemeMapper;
import com.ruoyi.system.service.IVppKbService;
import com.ruoyi.system.service.IVppSchemeService;
import com.ruoyi.system.service.support.VppDeepSeekClient;
import com.ruoyi.system.service.support.VppTermGlossary;

/**
 * VPP-调控与电价知识库 + 服务助手（DeepSeek 问答入库）+ 规则建议。
 */
@Service
public class VppKbServiceImpl implements IVppKbService
{
    @Autowired
    private VppKbMapper kbMapper;

    @Autowired
    private VppSchemeMapper schemeMapper;

    @Autowired
    private VppControlMapper controlMapper;

    @Autowired
    private VppMeterMapper meterMapper;

    @Autowired
    private VppDeviceMapper deviceMapper;

    @Autowired
    private VppDeepSeekClient deepSeekClient;

    @Autowired
    private IVppSchemeService schemeService;

    @Override
    public List<VppKbArticle> selectList(VppKbArticle query)
    {
        return kbMapper.selectList(query);
    }

    @Override
    public VppKbArticle selectById(Long articleId)
    {
        return kbMapper.selectById(articleId);
    }

    @Override
    public int insert(VppKbArticle article)
    {
        if (StringUtils.isEmpty(article.getStatus())) article.setStatus("0");
        if (StringUtils.isEmpty(article.getScenario())) article.setScenario("PEAK_DOWN");
        if (StringUtils.isEmpty(article.getResourceType())) article.setResourceType("ALL");
        if (article.getPriority() == null) article.setPriority(50);
        return kbMapper.insert(article);
    }

    @Override
    public int update(VppKbArticle article)
    {
        return kbMapper.update(article);
    }

    @Override
    public int deleteById(Long articleId)
    {
        return kbMapper.deleteById(articleId);
    }

    @Override
    public Map<String, Object> adviseByDemand(Long demandId)
    {
        VppGovDemand demand = schemeMapper.selectDemandById(demandId);
        if (demand == null)
        {
            throw new ServiceException("电网调控需求不存在");
        }

        VppControlPlan q = new VppControlPlan();
        q.setDemandId(demandId);
        List<VppControlPlan> plans = controlMapper.selectPlanList(q);

        Map<Long, BigDecimal> meterTargets = new LinkedHashMap<>();
        if (plans != null)
        {
            for (VppControlPlan plan : plans)
            {
                List<VppControlPlanItem> items = controlMapper.selectPlanItems(plan.getPlanId());
                if (items != null)
                {
                    for (VppControlPlanItem item : items)
                    {
                        Long mid = item.getMeterId();
                        if (mid == null) continue;
                        BigDecimal t = item.getTargetDownMw();
                        if (t == null) t = BigDecimal.ZERO;
                        meterTargets.merge(mid, t, BigDecimal::add);
                    }
                }
            }
        }

        if (meterTargets.isEmpty())
        {
            VppMeter mq = new VppMeter();
            mq.setStatus("0");
            List<VppMeter> meters = meterMapper.selectVppMeterList(mq);
            if (meters == null || meters.isEmpty())
            {
                throw new ServiceException("暂无户号资源，请先初始化示范数据或编制计划");
            }
            BigDecimal target = demand.getTargetDownMw() != null ? demand.getTargetDownMw() : BigDecimal.ZERO;
            BigDecimal each = target.divide(BigDecimal.valueOf(meters.size()), 3, RoundingMode.HALF_UP);
            for (VppMeter m : meters)
            {
                meterTargets.put(m.getMeterId(), each);
            }
        }

        List<VppKbAdviceItem> adviceList = new ArrayList<>();
        BigDecimal totalTarget = BigDecimal.ZERO;
        for (Map.Entry<Long, BigDecimal> e : meterTargets.entrySet())
        {
            VppMeter meter = meterMapper.selectVppMeterById(e.getKey());
            if (meter == null) continue;
            totalTarget = totalTarget.add(nvl(e.getValue()));
            adviceList.addAll(buildAdviceForMeter(demand, meter, nvl(e.getValue())));
        }

        List<VppKbArticle> common = kbMapper.selectForAdvice("ALL", "PEAK_DOWN");
        for (VppKbArticle a : common)
        {
            if ("CHECKLIST".equals(a.getActionCode()))
            {
                VppKbAdviceItem item = new VppKbAdviceItem();
                item.setMeterId(null);
                item.setMeterName("全局");
                item.setResourceType("ALL");
                item.setTargetDownMw(demand.getTargetDownMw());
                item.setActionCode(a.getActionCode());
                item.setActionTitle(a.getTitle());
                item.setSuggestion(a.getSummary());
                item.setDetail(a.getContent());
                item.setParamHint(a.getParamHint());
                item.setArticleId(a.getArticleId());
                item.setScore(a.getPriority());
                adviceList.add(item);
                break;
            }
        }

        Map<String, Object> out = new HashMap<>();
        out.put("demand", demand);
        out.put("planCount", plans == null ? 0 : plans.size());
        out.put("meterCount", meterTargets.size());
        out.put("allocatedMw", totalTarget);
        out.put("gapMw", nvl(demand.getTargetDownMw()).subtract(totalTarget).max(BigDecimal.ZERO));
        out.put("adviceList", adviceList);
        out.put("engine", "KB-Rule-v1");
        out.put("note", "规则引擎：按户号分摊与知识库模板给出参数建议（确定性逻辑）。运维问答请用「服务助手」。");
        return out;
    }

    @Override
    public Map<String, Object> chat(String message, String username)
    {
        String q = message == null ? "" : message.trim();
        if (StringUtils.isEmpty(q))
        {
            throw new ServiceException("请输入要咨询的问题");
        }

        List<Map<String, String>> guides = VppTermGlossary.matchGuides(q, 3);
        List<Map<String, String>> terms = VppTermGlossary.matchTerms(q, 5);
        List<Map<String, Object>> kbHits = searchKb(q, 4);

        // DeepSeek 未配置时回退本地检索，避免问答完全不可用
        if (!deepSeekClient.isReady())
        {
            Map<String, Object> fallback = chatByLocalRetrieval(q, guides, terms, kbHits);
            fallback.put("kbSaved", false);
            fallback.put("deepSeekReady", false);
            fallback.put("note", "DeepSeek 未配置，已用本地词表/知识库检索回答；配置 api-key 后将按问题调用大模型并写入知识库。");
            return fallback;
        }

        StringBuilder ctx = new StringBuilder();
        if (!guides.isEmpty())
        {
            ctx.append("【运维指引参考】\n");
            for (Map<String, String> g : guides)
            {
                ctx.append("- ").append(g.get("title")).append("：").append(g.get("answer")).append('\n');
            }
        }
        if (!terms.isEmpty())
        {
            ctx.append("【名词参考】\n");
            int n = 0;
            for (Map<String, String> t : terms)
            {
                if (++n > 4) break;
                ctx.append("- ").append(t.get("name")).append("：").append(t.get("meaning")).append('\n');
            }
        }
        if (!kbHits.isEmpty())
        {
            ctx.append("【已有知识库条目】\n");
            for (Map<String, Object> k : kbHits)
            {
                ctx.append("- ").append(k.get("title")).append("：").append(k.get("summary")).append('\n');
            }
        }

        String system = """
            你是校园/商业综合体虚拟电厂（VPP）服务助手。根据用户问题作答，并可把可沉淀的调控经验整理成知识库条目。
            只输出一个 JSON 对象（不要 Markdown 代码块），字段：
            {
              "reply": "给用户看的完整回答，中文，条理清晰，可含操作步骤",
              "save": true或false,
              "title": "入库标题，≤40字；save=false 可空",
              "summary": "入库摘要，≤80字",
              "content": "入库正文，含问题要点、结论、操作建议",
              "resourceType": "LOAD|STORAGE|PV|CHARGE|PRICE|ALL 之一",
              "scenario": "PEAK_DOWN|VALLEY_UP|EMERGENCY 之一",
              "keywords": "逗号分隔关键词",
              "actionCode": "如 AC_TEMP/ESS_DISCHARGE/QA_TIP/PRICE_ERR，可空",
              "paramHint": "参数提示，可空"
            }
            规则：
            1) reply 必须回答用户问题；可参考下方参考资料，勿编造本系统不存在的菜单。
            2) 闲聊、寒暄、纯重复已有知识且无新经验 → save=false。
            3) 有可复用的调控/运维/电价经验、名词深解、操作流程 → save=true，并填全入库字段。
            4) resourceType：空调负荷相关 LOAD；储能 STORAGE；光伏/电源 PV；充电/复合 CHARGE；电价 PRICE；泛化 ALL。
            """;

        String user = "用户问题：\n" + q + "\n\n参考资料：\n"
            + (ctx.length() == 0 ? "（暂无本地命中）\n" : ctx.toString());

        String raw = deepSeekClient.chat(system, user);
        Map<String, Object> parsed = deepSeekClient.parseJsonObject(raw);

        String reply = strVal(parsed.get("reply"));
        if (StringUtils.isEmpty(reply))
        {
            reply = raw;
        }

        List<Map<String, Object>> sources = new ArrayList<>();
        Map<String, Object> aiSrc = new LinkedHashMap<>();
        aiSrc.put("type", "ai");
        aiSrc.put("title", "DeepSeek 问答");
        sources.add(aiSrc);
        for (Map<String, Object> k : kbHits)
        {
            sources.add(k);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("reply", reply);
        out.put("sources", sources);
        out.put("termHits", terms);
        out.put("guideHits", guides);
        out.put("kbHits", kbHits);
        out.put("engine", "DeepSeek");
        out.put("role", "服务助手（大模型问答）");
        out.put("deepSeekReady", true);
        out.put("kbSaved", false);

        boolean save = toBool(parsed.get("save"));
        if (save)
        {
            try
            {
                VppKbArticle article = buildChatKbArticle(parsed, q, reply, username);
                insert(article);
                out.put("kbSaved", true);
                out.put("kbArticleId", article.getArticleId());
                out.put("kbTitle", article.getTitle());
                Map<String, Object> savedSrc = new LinkedHashMap<>();
                savedSrc.put("type", "kb");
                savedSrc.put("title", "已入库·" + article.getTitle());
                savedSrc.put("articleId", article.getArticleId());
                sources.add(0, savedSrc);
                out.put("note", "回答由 DeepSeek 生成，并已写入调控知识库。");
            }
            catch (Exception e)
            {
                out.put("kbError", e.getMessage());
                out.put("note", "回答由 DeepSeek 生成；写入知识库失败：" + e.getMessage());
            }
        }
        else
        {
            out.put("note", "回答由 DeepSeek 生成；本轮未写入知识库（闲聊或无新经验）。");
        }
        return out;
    }

    /** DeepSeek 未就绪时的本地检索问答（兼容旧逻辑） */
    private Map<String, Object> chatByLocalRetrieval(String q, List<Map<String, String>> guides,
        List<Map<String, String>> terms, List<Map<String, Object>> kbHits)
    {
        boolean defineVpp = q.contains("什么是虚拟电厂") || q.contains("虚拟电厂是什么")
            || ((q.contains("什么是") || q.contains("是什么")) && q.length() <= 16 && q.contains("虚拟电厂"));
        if (!defineVpp)
        {
            List<Map<String, String>> focused = new ArrayList<>();
            for (Map<String, String> t : terms)
            {
                if (!"虚拟电厂".equals(t.get("name")))
                {
                    focused.add(t);
                }
            }
            terms = focused;
        }

        StringBuilder reply = new StringBuilder();
        List<Map<String, Object>> sources = new ArrayList<>();

        if (!guides.isEmpty())
        {
            Map<String, String> top = guides.get(0);
            reply.append(top.get("answer"));
            Map<String, Object> src = new LinkedHashMap<>();
            src.put("type", "guide");
            src.put("title", top.get("title"));
            src.put("score", top.get("score"));
            sources.add(src);
            if (guides.size() > 1)
            {
                reply.append("\n\n相关运维指引：");
                for (int i = 1; i < guides.size(); i++)
                {
                    reply.append("\n· ").append(guides.get(i).get("title"));
                }
            }
        }

        if (!terms.isEmpty())
        {
            if (reply.length() > 0) reply.append("\n\n");
            reply.append("【名词解释】");
            int n = 0;
            for (Map<String, String> t : terms)
            {
                if (++n > 3) break;
                reply.append("\n· ").append(t.get("name")).append("：").append(t.get("meaning"));
                Map<String, Object> src = new LinkedHashMap<>();
                src.put("type", "term");
                src.put("title", t.get("name"));
                src.put("score", t.get("score"));
                sources.add(src);
            }
        }

        if (!kbHits.isEmpty())
        {
            if (reply.length() > 0) reply.append("\n\n");
            reply.append("【知识库参考】");
            for (Map<String, Object> k : kbHits)
            {
                reply.append("\n· ").append(k.get("title")).append(" — ").append(k.get("summary"));
                sources.add(k);
            }
        }

        if (reply.length() == 0)
        {
            reply.append("暂未精确匹配到词条。请配置 DeepSeek（application-local.yml 中 vpp.deepseek.api-key）后重试，或到【调控与电价知识库】补充条目。");
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("reply", reply.toString());
        out.put("sources", sources);
        out.put("termHits", terms);
        out.put("guideHits", guides);
        out.put("kbHits", kbHits);
        out.put("engine", "VPP-Assistant-v1");
        out.put("role", "服务助手（本地检索）");
        return out;
    }

    private VppKbArticle buildChatKbArticle(Map<String, Object> parsed, String question, String reply, String username)
    {
        String title = strVal(parsed.get("title"));
        if (StringUtils.isEmpty(title))
        {
            title = question.length() > 36 ? question.substring(0, 36) + "…" : question;
        }
        if (title.length() > 100) title = title.substring(0, 100);

        String summary = strVal(parsed.get("summary"));
        if (StringUtils.isEmpty(summary))
        {
            summary = reply.length() > 80 ? reply.substring(0, 80) : reply;
        }
        if (summary.length() > 255) summary = summary.substring(0, 255);

        String content = strVal(parsed.get("content"));
        if (StringUtils.isEmpty(content))
        {
            content = "【用户问题】\n" + question + "\n\n【助手回答】\n" + reply;
        }
        else if (!content.contains(question))
        {
            content = "【用户问题】\n" + question + "\n\n" + content;
        }

        String resourceType = strVal(parsed.get("resourceType")).toUpperCase();
        if (!List.of("LOAD", "STORAGE", "PV", "CHARGE", "PRICE", "ALL").contains(resourceType))
        {
            resourceType = "ALL";
        }
        String scenario = strVal(parsed.get("scenario")).toUpperCase();
        if (!List.of("PEAK_DOWN", "VALLEY_UP", "EMERGENCY").contains(scenario))
        {
            scenario = "PEAK_DOWN";
        }
        String keywords = strVal(parsed.get("keywords"));
        if (keywords.length() > 200) keywords = keywords.substring(0, 200);
        String actionCode = strVal(parsed.get("actionCode"));
        if (StringUtils.isEmpty(actionCode)) actionCode = "QA_TIP";
        if (actionCode.length() > 32) actionCode = actionCode.substring(0, 32);
        String paramHint = strVal(parsed.get("paramHint"));
        if (paramHint.length() > 100) paramHint = paramHint.substring(0, 100);

        VppKbArticle article = new VppKbArticle();
        article.setTitle(title);
        article.setResourceType(resourceType);
        article.setScenario(scenario);
        article.setKeywords(StringUtils.isEmpty(keywords) ? "服务助手,问答" : keywords);
        article.setSummary(summary);
        article.setContent(content);
        article.setActionCode(actionCode);
        article.setParamHint(paramHint);
        article.setPriority(45);
        article.setStatus("0");
        article.setCreateBy(StringUtils.isEmpty(username) ? "deepseek" : username);
        article.setRemark("服务助手·DeepSeek问答沉淀");
        return article;
    }

    private static String strVal(Object o)
    {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private static boolean toBool(Object o)
    {
        if (o instanceof Boolean) return (Boolean) o;
        if (o == null) return false;
        String s = String.valueOf(o).trim();
        return "true".equalsIgnoreCase(s) || "1".equals(s) || "yes".equalsIgnoreCase(s);
    }

    @Override
    public Map<String, Object> draftScheme(String message)
    {
        String q = message == null ? "" : message.trim();
        if (StringUtils.isEmpty(q))
        {
            throw new ServiceException("请描述电网需求与资源/商场情况");
        }
        if (!deepSeekClient.isReady())
        {
            throw new ServiceException("DeepSeek 未就绪：请配置 application-local.yml 中的 vpp.deepseek.api-key 后重启后端");
        }

        StringBuilder meterCtx = new StringBuilder();
        VppMeter mq = new VppMeter();
        mq.setStatus("0");
        List<VppMeter> meters = meterMapper.selectVppMeterList(mq);
        int mi = 0;
        if (meters != null)
        {
            for (VppMeter m : meters)
            {
                if (++mi > 20) break;
                meterCtx.append("- ").append(m.getMeterNo() != null ? m.getMeterNo() : "")
                    .append(" / ").append(m.getMeterName() != null ? m.getMeterName() : "")
                    .append(" type=").append(m.getResourceType() != null ? m.getResourceType() : "")
                    .append(" ratedMw=").append(m.getRatedMw())
                    .append(" maxDownMw=").append(m.getMaxDownMw())
                    .append("\n");
            }
        }

        String system = """
            你是校园/商业综合体虚拟电厂（VPP）调控方案助手。根据用户描述的电网削峰需求与商场/楼宇资源情况，输出一个可入库的「调控分摊方案」。
            只输出 JSON（不要 Markdown 代码块），字段：
            {
              "schemeName": "方案名称，简洁中文",
              "allocMode": "BALANCED|INDUSTRY_FIRST|STORAGE_FIRST|CHARGE_FIRST|PRICE_WEIGHT|CONSUME_FIRST|AI_PPO 之一",
              "description": "方案说明，含适用场景、优先资源、风险注意，200字内",
              "summary": "给调度员浏览的要点列表，用换行分隔",
              "startPoint": 72,
              "endPoint": 83,
              "targetMw": 1.25
            }
            allocMode 含义：BALANCED=均衡分摊；INDUSTRY_FIRST=工业/大负荷优先；STORAGE_FIRST=储能优先；CHARGE_FIRST=充电设施优先；PRICE_WEIGHT=按预测电价加权，高价时段多削、低价时段少削，总削减电量不变；CONSUME_FIRST=优先负荷与充电、储能次之、光伏限发垫后；AI_PPO=调用安全约束 PPO 模型按资源组协同分摊，服务不可用时回退均衡分摊。
            若用户提到商场空调/暖通为主，倾向 BALANCED 或 INDUSTRY_FIRST；储能可放电支撑选 STORAGE_FIRST；充电有序限功率选 CHARGE_FIRST；强调按电价时段省钱选 PRICE_WEIGHT；强调绿电消纳、不愿弃光选 CONSUME_FIRST；需要体现强化学习算法先进性或多资源协同优化时选 AI_PPO。
            startPoint / endPoint 是 96 点日内索引（15 分钟一点），取值 0~95：0=00:00、72=18:00、83=20:45、95=23:45，必须 startPoint <= endPoint。
            targetMw 是削峰目标，单位 MW，正数，典型量级 0.5~5 MW。
            若用户描述里能明确判断出调控时段（如"晚高峰 18 点到 21 点"）就填 startPoint / endPoint，能判断出削峰目标（如"下调 1.25 MW"）就填 targetMw；
            判断不出来就省略这几个字段，不要编造，targetMw 不要填 0。
            """;

        String user = "用户场景描述：\n" + q + "\n\n系统现有户号资源摘要：\n"
            + (meterCtx.length() == 0 ? "（暂无户号数据）\n" : meterCtx.toString());

        String content = deepSeekClient.chat(system, user);
        Map<String, Object> parsed = deepSeekClient.parseJsonObject(content);

        String alloc = String.valueOf(parsed.getOrDefault("allocMode", "BALANCED")).trim().toUpperCase();
        if (!deepSeekClient.allowedAllocModes().contains(alloc))
        {
            alloc = "BALANCED";
        }
        String name = String.valueOf(parsed.getOrDefault("schemeName", "AI调控方案")).trim();
        if (name.length() > 64) name = name.substring(0, 64);
        String desc = String.valueOf(parsed.getOrDefault("description", "")).trim();
        if (desc.length() > 255) desc = desc.substring(0, 255);
        String summary = String.valueOf(parsed.getOrDefault("summary", desc)).trim();

        // 时段与削峰目标：草稿只是建议，模型输出格式不对就置 null 丢弃，绝不抛异常打断用户。
        // 能带过去就让「草稿→需求」链路完整（赛题要求的时段/模式/目标三项带入），带不过去前端会忽略缺失参数。
        Integer startPoint = parsePoint(parsed.get("startPoint"));
        Integer endPoint = parsePoint(parsed.get("endPoint"));
        if (startPoint != null && endPoint != null && startPoint > endPoint)
        {
            startPoint = null;
            endPoint = null;
        }
        BigDecimal targetMw = parsePositiveMw(parsed.get("targetMw"));

        Map<String, Object> draft = new LinkedHashMap<>();
        draft.put("schemeName", name);
        draft.put("allocMode", alloc);
        draft.put("description", desc);
        draft.put("summary", summary);
        draft.put("status", "0");
        if (startPoint != null) draft.put("startPoint", startPoint);
        if (endPoint != null) draft.put("endPoint", endPoint);
        if (targetMw != null) draft.put("targetMw", targetMw);

        StringBuilder reply = new StringBuilder();
        reply.append("已根据你的描述起草调控方案，请浏览后点击「确认入库」。\n\n");
        reply.append("方案名称：").append(name).append("\n");
        reply.append("分摊模式：").append(alloc).append("\n");
        if (startPoint != null && endPoint != null)
        {
            reply.append("建议时段：").append(pointLabel(startPoint))
                .append(" ~ ").append(pointLabel(endPoint))
                .append("（").append(startPoint).append("~").append(endPoint).append(" 点）\n");
        }
        if (targetMw != null)
        {
            reply.append("建议削峰目标：").append(targetMw).append(" MW\n");
        }
        reply.append("说明：").append(desc).append("\n");
        if (StringUtils.isNotEmpty(summary))
        {
            reply.append("\n要点：\n").append(summary);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("reply", reply.toString());
        out.put("schemeDraft", draft);
        out.put("engine", "DeepSeek");
        out.put("role", "服务助手（方案起草）");
        out.put("sources", List.of(Map.of("type", "ai", "title", "DeepSeek 方案草稿")));
        return out;
    }

    /**
     * 96 点日内索引校验（15 分钟一点）：必须是 0~95 的整数。
     * 草稿是"建议"而非"指令"，解析不出来或越界一律返回 null 由调用方丢弃，不抛异常。
     */
    private static Integer parsePoint(Object raw)
    {
        if (raw == null)
        {
            return null;
        }
        try
        {
            int v = new BigDecimal(String.valueOf(raw).trim()).intValue();
            return (v >= 0 && v <= 95) ? Integer.valueOf(v) : null;
        }
        catch (Exception e)
        {
            return null;
        }
    }

    /**
     * 削峰目标校验：正数 MW，保留 3 位 HALF_UP（金额/电量一律 BigDecimal，不用 double）。
     * 非正数、非数字、解析失败都返回 null 丢弃。
     */
    private static BigDecimal parsePositiveMw(Object raw)
    {
        if (raw == null)
        {
            return null;
        }
        try
        {
            BigDecimal v = new BigDecimal(String.valueOf(raw).trim());
            return v.compareTo(BigDecimal.ZERO) > 0 ? v.setScale(3, RoundingMode.HALF_UP) : null;
        }
        catch (Exception e)
        {
            return null;
        }
    }

    @Override
    public Map<String, Object> confirmScheme(Map<String, Object> draft, String username)
    {
        if (draft == null || draft.isEmpty())
        {
            throw new ServiceException("草稿为空");
        }
        String name = String.valueOf(draft.getOrDefault("schemeName", "")).trim();
        String alloc = String.valueOf(draft.getOrDefault("allocMode", "BALANCED")).trim().toUpperCase();
        String desc = String.valueOf(draft.getOrDefault("description", "")).trim();
        if (StringUtils.isEmpty(name))
        {
            throw new ServiceException("方案名称不能为空");
        }
        if (!deepSeekClient.allowedAllocModes().contains(alloc))
        {
            throw new ServiceException("分摊模式无效，可选 BALANCED / INDUSTRY_FIRST / STORAGE_FIRST / CHARGE_FIRST / PRICE_WEIGHT / CONSUME_FIRST / AI_PPO");
        }
        if (desc.length() > 255)
        {
            desc = desc.substring(0, 255);
        }

        VppControlScheme scheme = new VppControlScheme();
        String code = "AI" + new java.text.SimpleDateFormat("yyyyMMddHHmmss").format(new java.util.Date());
        scheme.setSchemeCode(code);
        scheme.setSchemeName(name.length() > 64 ? name.substring(0, 64) : name);
        scheme.setAllocMode(alloc);
        scheme.setDescription(desc);
        scheme.setStatus("0");
        scheme.setCreateBy(username);
        schemeService.insertScheme(scheme);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("schemeId", scheme.getSchemeId());
        out.put("schemeCode", scheme.getSchemeCode());
        out.put("schemeName", scheme.getSchemeName());
        out.put("allocMode", scheme.getAllocMode());
        out.put("msg", "已写入调控方案库");
        return out;
    }

    private List<Map<String, Object>> searchKb(String question, int limit)
    {
        VppKbArticle query = new VppKbArticle();
        query.setStatus("0");
        List<VppKbArticle> all = kbMapper.selectList(query);
        List<Map<String, Object>> hit = new ArrayList<>();
        if (all == null || all.isEmpty()) return hit;

        String q = question.toLowerCase();
        boolean priceTopic = isPriceTopic(q);
        boolean capacityTopic = q.contains("可调") || q.contains("容量") || q.contains("潜力")
            || q.contains("缩水") || q.contains("申报") || q.contains("聚合");

        for (VppKbArticle a : all)
        {
            String type = StringUtils.nvl(a.getResourceType(), "ALL");
            // 非电价问题不召回电价误差复盘，避免污染运维问答
            if ("PRICE".equals(type) && !priceTopic)
            {
                continue;
            }
            // 电价问题优先电价条；纯调控容量问题跳过无关光伏限发弱匹配可靠分数阈值过滤

            int score = scoreKbArticle(q, a);
            if ("PRICE".equals(type) && priceTopic)
            {
                score += 6;
            }
            if (capacityTopic && ("LOAD".equals(type) || "STORAGE".equals(type)
                || "CHARGE".equals(type) || "ALL".equals(type)))
            {
                score += 2;
            }
            if (score < 8)
            {
                continue;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("type", "kb");
            m.put("title", a.getTitle());
            m.put("summary", a.getSummary());
            m.put("articleId", a.getArticleId());
            m.put("resourceType", type);
            m.put("score", score);
            hit.add(m);
        }
        hit.sort((a, b) -> Integer.compare((Integer) b.get("score"), (Integer) a.get("score")));
        if (hit.size() > limit) return new ArrayList<>(hit.subList(0, limit));
        return hit;
    }

    private static boolean isPriceTopic(String q)
    {
        return q.contains("电价") || q.contains("误差") || q.contains("预测对比")
            || q.contains("复盘") || q.contains("现货") || q.contains("mae")
            || q.contains("mape") || q.contains("峰时");
    }

    /** 知识库打分：标题/关键词整词命中为主，避免整句碎片误伤。 */
    private static int scoreKbArticle(String q, VppKbArticle a)
    {
        int score = 0;
        String title = StringUtils.nvl(a.getTitle(), "");
        String kw = StringUtils.nvl(a.getKeywords(), "");
        String summary = StringUtils.nvl(a.getSummary(), "");
        String titleLow = title.toLowerCase();
        if (!title.isEmpty() && q.contains(titleLow))
        {
            score += 16;
        }
        for (String part : kw.split("[,，、\\s]+"))
        {
            if (part == null) continue;
            String p = part.trim().toLowerCase();
            if (p.length() < 2) continue;
            if (q.contains(p))
            {
                score += p.length() <= 2 ? 3 : 6;
            }
        }
        // 摘要短词命中（仅作补充）
        for (String key : new String[] {"削峰", "填谷", "空调", "储能", "充电", "光伏", "可调", "容量", "申报", "误差", "电价", "预测"})
        {
            if (q.contains(key) && (summary.contains(key) || title.contains(key)))
            {
                score += 3;
            }
        }
        return score;
    }

    private List<VppKbAdviceItem> buildAdviceForMeter(VppGovDemand demand, VppMeter meter, BigDecimal targetMw)
    {
        List<VppDevice> devices = deviceMapper.selectByMeterId(meter.getMeterId());
        if (devices != null && !devices.isEmpty())
        {
            List<VppKbAdviceItem> all = new ArrayList<>();
            BigDecimal weightSum = BigDecimal.ZERO;
            for (VppDevice d : devices)
            {
                BigDecimal w = d.getRatedMw() != null && d.getRatedMw().compareTo(BigDecimal.ZERO) > 0
                    ? d.getRatedMw() : BigDecimal.ONE;
                weightSum = weightSum.add(w);
            }
            if (weightSum.compareTo(BigDecimal.ZERO) <= 0)
            {
                weightSum = BigDecimal.valueOf(devices.size());
            }
            for (VppDevice d : devices)
            {
                BigDecimal w = d.getRatedMw() != null && d.getRatedMw().compareTo(BigDecimal.ZERO) > 0
                    ? d.getRatedMw() : BigDecimal.ONE;
                BigDecimal share = targetMw.multiply(w).divide(weightSum, 3, RoundingMode.HALF_UP);
                VppMeter view = overlayDevice(meter, d);
                List<VppKbAdviceItem> part = buildAdviceForMeterLegacy(demand, view, share);
                for (VppKbAdviceItem item : part)
                {
                    String name = StringUtils.isNotEmpty(d.getDeviceName()) ? d.getDeviceName() : d.getDeviceCode();
                    item.setMeterName(meter.getMeterName() + " / " + name);
                    if (StringUtils.isNotEmpty(item.getSuggestion()))
                    {
                        item.setSuggestion("【设备 " + d.getDeviceCode() + "】" + item.getSuggestion());
                    }
                }
                all.addAll(part);
            }
            return all;
        }
        return buildAdviceForMeterLegacy(demand, meter, targetMw);
    }

    /** 把设备明细叠到户号视图上，供建议模板复用原逻辑 */
    private VppMeter overlayDevice(VppMeter meter, VppDevice d)
    {
        VppMeter m = new VppMeter();
        m.setMeterId(meter.getMeterId());
        m.setMeterName(meter.getMeterName());
        m.setMeterNo(meter.getMeterNo());
        m.setCustomerId(meter.getCustomerId());
        m.setAggregateMw(meter.getAggregateMw());
        m.setResourceType(StringUtils.isNotEmpty(d.getResourceType()) ? d.getResourceType() : meter.getResourceType());
        m.setDeviceSubtype(d.getDeviceSubtype());
        m.setDeviceModel(d.getDeviceModel());
        m.setDeviceCount(d.getDeviceCount());
        m.setControlMode(d.getControlMode());
        m.setSetpointDefault(d.getSetpointDefault());
        m.setSetpointMin(d.getSetpointMin());
        m.setSetpointMax(d.getSetpointMax());
        m.setCapacityMwh(d.getCapacityMwh());
        m.setSocMinPct(d.getSocMinPct());
        m.setRatedMw(d.getRatedMw());
        m.setMaxUpMw(d.getMaxUpMw());
        m.setMaxDownMw(d.getMaxDownMw());
        m.setLocationNote(d.getLocationNote());
        m.setDeviceDetail(d.getRemark());
        return m;
    }

    private List<VppKbAdviceItem> buildAdviceForMeterLegacy(VppGovDemand demand, VppMeter meter, BigDecimal targetMw)
    {
        String type = StringUtils.isEmpty(meter.getResourceType()) ? "LOAD" : meter.getResourceType();
        List<VppKbArticle> articles = kbMapper.selectForAdvice(type, "PEAK_DOWN");
        List<VppKbAdviceItem> list = new ArrayList<>();
        if (articles == null || articles.isEmpty())
        {
            VppKbAdviceItem fallback = new VppKbAdviceItem();
            fallback.setMeterId(meter.getMeterId());
            fallback.setMeterName(meter.getMeterName());
            fallback.setResourceType(type);
            fallback.setTargetDownMw(targetMw);
            fallback.setActionCode("GENERIC");
            fallback.setActionTitle("通用下调");
            fallback.setSuggestion("请按分摊目标下调约 " + targetMw + " MW，并与现场负责人确认可执行点。");
            fallback.setDetail(deviceProfile(meter) + "知识库暂无该类型专属条目，请补充。");
            fallback.setScore(99);
            list.add(fallback);
            return list;
        }

        VppKbArticle primary = null;
        String subtype = meter.getDeviceSubtype();
        for (VppKbArticle a : articles)
        {
            if (!type.equals(a.getResourceType())) continue;
            if (StringUtils.isNotEmpty(subtype) && StringUtils.isNotEmpty(a.getKeywords())
                && a.getKeywords().contains(subtypeLabel(subtype)))
            {
                primary = a;
                break;
            }
            if (primary == null) primary = a;
        }
        if (primary == null) primary = articles.get(0);

        VppKbAdviceItem item = new VppKbAdviceItem();
        item.setMeterId(meter.getMeterId());
        item.setMeterName(meter.getMeterName());
        item.setResourceType(type);
        item.setTargetDownMw(targetMw);
        item.setActionCode(primary.getActionCode());
        item.setActionTitle(primary.getTitle());
        item.setParamHint(primary.getParamHint());
        item.setArticleId(primary.getArticleId());
        item.setScore(primary.getPriority());
        item.setDetail(deviceProfile(meter) + primary.getContent());
        item.setSuggestion(buildConcreteSuggestion(type, meter, targetMw, demand, primary));
        list.add(item);

        int n = 0;
        for (VppKbArticle a : articles)
        {
            if (a.getArticleId().equals(primary.getArticleId())) continue;
            if (!type.equals(a.getResourceType())) continue;
            if (++n > 1) break;
            VppKbAdviceItem extra = new VppKbAdviceItem();
            extra.setMeterId(meter.getMeterId());
            extra.setMeterName(meter.getMeterName());
            extra.setResourceType(type);
            extra.setTargetDownMw(targetMw);
            extra.setActionCode(a.getActionCode());
            extra.setActionTitle(a.getTitle());
            extra.setSuggestion(a.getSummary());
            extra.setDetail(a.getContent());
            extra.setParamHint(a.getParamHint());
            extra.setArticleId(a.getArticleId());
            extra.setScore(a.getPriority());
            list.add(extra);
        }
        return list;
    }

    private String buildConcreteSuggestion(String type, VppMeter meter, BigDecimal targetMw,
        VppGovDemand demand, VppKbArticle article)
    {
        int start = demand.getStartPoint() != null ? demand.getStartPoint() : 72;
        int end = demand.getEndPoint() != null ? demand.getEndPoint() : 83;
        String window = pointLabel(start) + "~" + pointLabel(end);
        BigDecimal agg = meter.getAggregateMw() != null && meter.getAggregateMw().compareTo(BigDecimal.ZERO) > 0
            ? meter.getAggregateMw() : new BigDecimal("1");
        BigDecimal ratio = targetMw.divide(agg, 4, RoundingMode.HALF_UP);
        BigDecimal pct = ratio.multiply(new BigDecimal("100")).setScale(1, RoundingMode.HALF_UP);
        String ctrl = controlLabel(meter.getControlMode());
        int count = meter.getDeviceCount() != null && meter.getDeviceCount() > 0 ? meter.getDeviceCount() : 1;
        String loc = StringUtils.isNotEmpty(meter.getLocationNote()) ? meter.getLocationNote() : "登记地址";

        if ("AC_TEMP".equals(article.getActionCode()) || "LOAD".equals(type))
        {
            BigDecimal cur = meter.getSetpointDefault() != null ? meter.getSetpointDefault() : new BigDecimal("26");
            BigDecimal max = meter.getSetpointMax() != null ? meter.getSetpointMax() : new BigDecimal("28");
            int delta = 1;
            if (ratio.compareTo(new BigDecimal("0.08")) > 0) delta = 2;
            if (ratio.compareTo(new BigDecimal("0.15")) > 0) delta = 3;
            BigDecimal targetTemp = cur.add(BigDecimal.valueOf(delta));
            if (targetTemp.compareTo(max) > 0) targetTemp = max;
            delta = targetTemp.subtract(cur).setScale(0, RoundingMode.HALF_UP).intValue();
            if (delta < 1) delta = 1;
            String subtype = subtypeLabel(meter.getDeviceSubtype());
            return String.format(
                "户号「%s」[%s×%d，%s] 建议 %s 下调约 %s MW（约占综合负荷 %s%%）：将%s从当前 %s℃上调至 %s℃（可调上限 %s℃），位置：%s。控制方式：%s。",
                meter.getMeterName(), subtype, count, StringUtils.nvl(meter.getDeviceModel(), "未填型号"),
                window, targetMw, pct, subtype, cur.stripTrailingZeros().toPlainString(),
                targetTemp.stripTrailingZeros().toPlainString(), max.stripTrailingZeros().toPlainString(), loc, ctrl);
        }
        if ("STORAGE".equals(type) || "ESS_DISCHARGE".equals(article.getActionCode()))
        {
            BigDecimal power = targetMw;
            if (meter.getMaxDownMw() != null && meter.getMaxDownMw().compareTo(BigDecimal.ZERO) > 0)
            {
                power = targetMw.min(meter.getMaxDownMw());
            }
            BigDecimal socMin = meter.getSocMinPct() != null ? meter.getSocMinPct() : new BigDecimal("20");
            String cap = meter.getCapacityMwh() != null ? meter.getCapacityMwh() + " MWh" : "未登记容量";
            return String.format(
                "户号「%s」[储能 %s，容量 %s] 在 %s 窗口放电约 %s MW；执行前确认 SOC 不低于登记下限 %s%%。位置：%s。控制方式：%s。",
                meter.getMeterName(), StringUtils.nvl(meter.getDeviceModel(), "未填型号"), cap,
                window, power, socMin.stripTrailingZeros().toPlainString(), loc, ctrl);
        }
        if ("CHARGE".equals(type) || "EV_DELAY".equals(article.getActionCode()))
        {
            int limitPct = 50;
            if (ratio.compareTo(new BigDecimal("0.2")) > 0) limitPct = 30;
            if (ratio.compareTo(new BigDecimal("0.05")) < 0) limitPct = 70;
            return String.format(
                "户号「%s」[充电设施×%d] 在 %s 将功率限制为额定的 %d%%，或推迟预约至谷段；目标贡献下调约 %s MW。位置：%s。控制方式：%s。",
                meter.getMeterName(), count, window, limitPct, targetMw, loc, ctrl);
        }
        if ("PV".equals(type))
        {
            return String.format(
                "户号「%s」为光伏资源（%s）：峰时段下调一般不优先限发。目标 %s MW 建议优先由储能/负荷/充电承担。位置：%s。",
                meter.getMeterName(), StringUtils.nvl(meter.getDeviceModel(), subtypeLabel(meter.getDeviceSubtype())),
                targetMw, loc);
        }
        return String.format("户号「%s」在 %s 按分摊目标下调 %s MW；参考知识：%s",
            meter.getMeterName(), window, targetMw, article.getSummary());
    }

    private String deviceProfile(VppMeter meter)
    {
        StringBuilder sb = new StringBuilder();
        sb.append("【设备档案】");
        sb.append("细类=").append(subtypeLabel(meter.getDeviceSubtype()));
        if (StringUtils.isNotEmpty(meter.getDeviceModel())) sb.append("，型号=").append(meter.getDeviceModel());
        if (meter.getDeviceCount() != null) sb.append("，台数=").append(meter.getDeviceCount());
        sb.append("，控制=").append(controlLabel(meter.getControlMode()));
        if (meter.getSetpointDefault() != null)
        {
            sb.append("，设定=").append(meter.getSetpointDefault()).append("℃");
            if (meter.getSetpointMin() != null || meter.getSetpointMax() != null)
            {
                sb.append("(").append(meter.getSetpointMin()).append("~").append(meter.getSetpointMax()).append(")");
            }
        }
        if (meter.getCapacityMwh() != null) sb.append("，容量=").append(meter.getCapacityMwh()).append("MWh");
        if (meter.getSocMinPct() != null) sb.append("，SOC下限=").append(meter.getSocMinPct()).append("%");
        if (StringUtils.isNotEmpty(meter.getLocationNote())) sb.append("，位置=").append(meter.getLocationNote());
        if (StringUtils.isNotEmpty(meter.getDeviceDetail())) sb.append("，备注=").append(meter.getDeviceDetail());
        sb.append("\n\n");
        return sb.toString();
    }

    private String subtypeLabel(String code)
    {
        if (StringUtils.isEmpty(code)) return "未分类";
        switch (code)
        {
            case "AC_CENTRAL": return "中央空调";
            case "AC_SPLIT": return "分体空调";
            case "LIGHTING": return "照明负荷";
            case "OTHER_LOAD": return "其他负荷";
            case "ESS": return "电化学储能";
            case "EV_PILE": return "充电桩";
            case "EV_STATION": return "充电站";
            case "PV_ROOF": return "屋顶光伏";
            case "PV_GROUND": return "地面光伏";
            default: return code;
        }
    }

    private String controlLabel(String code)
    {
        if (StringUtils.isEmpty(code)) return "未登记";
        if ("REMOTE".equals(code)) return "远程可控";
        if ("LOCAL".equals(code)) return "现场手动";
        if ("SEMI".equals(code)) return "半自动";
        return code;
    }

    private String pointLabel(int point)
    {
        int h = point / 4;
        int m = (point % 4) * 15;
        return String.format("%02d:%02d", h, m);
    }

    private BigDecimal nvl(BigDecimal v)
    {
        return v == null ? BigDecimal.ZERO : v;
    }
}
