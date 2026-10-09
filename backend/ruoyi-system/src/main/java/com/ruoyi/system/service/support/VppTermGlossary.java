package com.ruoyi.system.service.support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 虚拟电厂名词表 + 运维引导：供「服务助手」问答检索。
 */
public final class VppTermGlossary
{
    private VppTermGlossary() {}

    public static final class Term
    {
        public final String name;
        public final String[] aliases;
        public final String meaning;

        Term(String name, String[] aliases, String meaning)
        {
            this.name = name;
            this.aliases = aliases;
            this.meaning = meaning;
        }
    }

    /** 运维引导：菜单用法 / 操作路径，不是简单开关规则。 */
    public static final class Guide
    {
        public final String title;
        public final String[] triggers;
        public final String answer;

        Guide(String title, String[] triggers, String answer)
        {
            this.title = title;
            this.triggers = triggers;
            this.answer = answer;
        }
    }

    private static final List<Term> TERMS = new ArrayList<>();
    private static final List<Guide> GUIDES = new ArrayList<>();

    static
    {
        add("虚拟电厂", new String[]{"VPP", "聚能云枢", "校园虚拟电厂"},
            "Virtual Power Plant：把分散的空调负荷、光伏、储能、充电桩等聚合成一个可统一调度的「虚拟」电厂，参与电网削峰填谷与收益结算。本系统叫「聚能云枢」。");
        add("聚合用户", new String[]{"客户", "参与方"},
            "接入虚拟电厂的企业/楼宇/园区主体。先建聚合用户，再挂户号资源。");
        add("户号资源", new String[]{"户号", "Meter", "可调资源"},
            "用户下的具体可调单元（一块表或一组设备）。含资源类型、容量、设备细类、设定温度等，是调控分摊与规则建议的基本对象。");
        add("资源类型", new String[]{"LOAD", "PV", "STORAGE", "CHARGE"},
            "LOAD=可调负荷（如空调/照明）；PV=分布式光伏；STORAGE=储能；CHARGE=充电设施。不同类型对应不同调控手段。");
        add("设备细类", new String[]{"中央空调", "分体空调", "设备型号"},
            "户号注册时的更细分类，例如中央空调、充电桩、屋顶光伏。服务助手与规则建议会据此给出更具体的操作说明。");
        add("削峰", new String[]{"下调", "peak", "PEAK_DOWN", "调峰削峰"},
            "高峰时段降低用电（或放电支撑），减轻电网压力。常见动作：空调上调设定温度、限功率充电、储能放电。");
        add("调峰", new String[]{"削峰填谷", "峰谷调节", "电量型辅助"},
            "按约定时段调整用电/出力，平抑负荷高峰或低谷，响应时间多为分钟～小时级，考核偏「电量/时段执行到位」。本系统演示的削峰填谷、96 点计划分摊，属于调峰类业务。");
        add("调频", new String[]{"频率调节", "AGC", "一次调频", "二次调频", "功率型辅助"},
            "跟踪电网频率或 AGC 指令，秒级～分钟级快速上下调节有功，维持系统频率稳定，考核偏「响应速度与跟踪精度」。对通讯时延、控制方式要求更高，本演示未接真实调频市场。");
        add("填谷", new String[]{"上调", "valley", "VALLEY_UP"},
            "低谷时段提高用电或充电，消化富余电力。本演示以削峰场景为主。");
        add("电网调控需求", new String[]{"调控需求", "电网需求", "demand"},
            "电网下发的削峰/调控指令：交易日、时段点、目标下调 MW、选用的分摊方案。可一键编制计划并模拟下发。");
        add("调控方案", new String[]{"方案库", "scheme", "分摊模式"},
            "如何把总需求分摊到各户号的策略，例如均衡分摊、工业优先、储能优先、充电优先。");
        add("调控计划", new String[]{"计划", "plan"},
            "落到具体户号与 96 点时段的下调目标。可由电网需求按方案自动生成，也可手工创建；支持模拟下发。");
        add("分摊", new String[]{"编制", "alloc"},
            "把电网总需求按方案拆到多个户号。容量优先取当日已提交可调申报窗口内下调均值，无申报才用户号最大可下调。");
        add("模拟下发", new String[]{"下发", "dispatch", "SIM"},
            "不连真实设备，在系统内按计划生成执行结果（成功/偏差），用于课程演示。真实设备下发属于 LIVE，当前未接硬件。");
        add("执行监测", new String[]{"执行", "execution", "监控"},
            "查看模拟/下发后每个点位的目标功率与执行结果，用于核对是否按计划响应。");
        add("可调能力", new String[]{"能力申报", "flex", "最大功率", "最小功率", "最大负荷", "最小负荷", "最大出力", "最小出力", "可调容量", "可用容量"},
            "户号按 15 分钟（96 点）申报各时段上下限：负荷资源称最大/最小负荷，电源资源称最大/最小出力，储能与聚合资源称最大/最小功率。提交后，「按方案编制」用（最大−最小）作分摊容量，计划明细各点目标也不会超过该点可调空间。");
        add("理论潜力与可用容量", new String[]{"理论潜力", "容量缩水", "实际可用", "潜力大", "缩水"},
            "登记的额定/最大可调是理论上限；真正可申报、可调用的容量还要扣减舒适约束、SOC 下限、通讯/控制方式、同时率与安全裕度，所以常出现「理论潜力大、实际可用缩水」。");
        add("96点", new String[]{"时段点", "15分钟"},
            "一天 24 小时按 15 分钟一段，共 96 个点（0~95）。例如 72≈18:00。负荷曲线、申报、计划都按点索引。");
        add("MW", new String[]{"兆瓦", "功率", "容量"},
            "功率单位。本系统额定功率、聚合容量、目标下调多用 MW 表示。");
        add("基线", new String[]{"baseline", "基线负荷"},
            "未调控时的参考负荷曲线。实际负荷与基线对比，可看调控效果。");
        add("响应级别", new String[]{"日前", "日内", "DAY_AHEAD", "INTRA_DAY"},
            "DAY_AHEAD=日前响应（提前一天安排）；INTRA_DAY=日内响应（当天临时调整）。");
        add("SOC", new String[]{"荷电状态", "储能下限"},
            "State of Charge，电池剩余电量百分比。放电时不能低于登记的 SOC 下限，避免过放。");
        add("设定温度", new String[]{"空调温度", "setpoint", "调温"},
            "空调当前设定℃及可调上下限。削峰时常建议上调 1~3℃以降低压缩机负荷。");
        add("控制方式", new String[]{"REMOTE", "远程可控", "手动"},
            "REMOTE=可远程下发；LOCAL=需现场手动；SEMI=半自动。影响建议里是否写「可远程执行」。");
        add("收益测算", new String[]{"结算", "激励", "违约", "settle"},
            "按执行效果计算激励电费、违约考核与净收益，形成商业闭环演示。");
        add("知识库", new String[]{"KB", "调控知识库", "调控与电价知识库", "电价知识"},
            "同时沉淀两类知识：① 空调调温、储能放电、有序充电等调控经验；② 预测对比中的电价调优误差判断与复盘。服务助手检索用于运维问答；规则建议也会引用调控类条目。");
        add("服务助手", new String[]{"运维助手", "名词解释", "问答", "AI助手", "业务助手"},
            "聊天式问答入口：解释本系统名词、指引菜单用法与运维步骤；也可结合知识库回答调控常识。这是本系统的 AI 能力定位，不是简单的「耗电高就关」。");
        add("调控规则建议", new String[]{"规则建议", "调控建议", "AI调控助手"},
            "选定电网需求后，按户号分摊与知识库模板输出可执行参数建议（规则引擎 KB-Rule-v1）。属于确定性编程逻辑，与服务助手的运维问答互补。");
        add("运营驾驶舱", new String[]{"驾驶舱", "cockpit", "大屏"},
            "汇总 KPI、负荷趋势、资源分布的运营总览大屏。");
        add("预测对比", new String[]{"电价对比", "调优误差判断", "电价误差", "误差判断"},
            "气象规则模型估测电价与山西现货模拟实际曲线的对比页。可自动生成调优误差判断，确认后写入调控与电价知识库的电价类条目。");
        add("需求响应", new String[]{"DR", "Demand Response", "负荷响应"},
            "用户侧根据电价信号或激励合同，主动调整用电的机制。常见分为价格型与激励型；虚拟电厂常把分散可调资源聚合后参与。");
        add("价格型需求响应", new String[]{"价格型", "分时电价", "TOU", "峰谷电价", "实时电价"},
            "靠电价信号引导用电：峰时贵、谷时便宜，用户自行决定是否减载/转移负荷，一般无单独「中标容量」合同。");
        add("激励型需求响应", new String[]{"激励型", "补贴型", "邀约响应", "容量补偿"},
            "电网/聚合商与用户约定：在指定时段按指令削减或上调功率，事后按响应量发放补贴或考核违约；本系统「电网调控需求 → 模拟下发」更接近激励型演示。");
        add("市场申报", new String[]{"电力市场申报", "申报容量", "报量报价"},
            "虚拟电厂向电力市场/调度报出可调容量、时段与价格（或响应意愿）。申报过高易考核，过低则错失收益；应基于【可调能力】96 点实际可用量，而非理论额定。");
        add("考核风险", new String[]{"偏差考核", "违约考核", "执行偏差"},
            "出清或指令下发后，实际响应与申报/计划偏差过大时，可能被扣减补偿或罚款。需预留安全裕度，并关注通讯与控制方式是否支撑按时执行。");

        guide("为什么可调容量会缩水",
            new String[]{"容量缩水", "理论潜力", "实际可用", "可调容量", "潜力大", "申报缩水", "为什么缩水", "可用容量"},
            "【为什么「理论潜力大、实际可用缩水」】\n"
                + "虚拟电厂聚合空调/储能/光伏/充电等资源时，户号上登记的额定功率、最大可下调，只是物理或合同上的上限。真正能申报到电力市场、能被调用的容量，通常还要扣减：\n"
                + "1) 舒适与工艺约束：空调只能调 1~3℃，不能按额定全砍；\n"
                + "2) 储能 SOC 下限与充放电倍率：可用放电功率远小于装机；\n"
                + "3) 同时率与分散性：资源不同时在线，聚合后不能简单相加；\n"
                + "4) 控制方式：LOCAL/半自动资源无法保证实时响应，申报时需打折；\n"
                + "5) 通讯与考核风险：留安全裕度，避免偏差考核。\n"
                + "本系统中：【可调能力】按 96 点申报的上下调，才是「按方案编制」优先采用的实际可用量；户号「最大可下调」更多是理论上限。建议先完善可调申报，再编制计划。");
        guide("如何新建电网调控需求",
            new String[]{"怎么建需求", "如何新建需求", "新建调控需求", "创建需求", "怎么下需求"},
            "路径：【调控执行 → 电网调控需求】→「新建需求」。填写交易日、时段点（96点）、目标下调 MW，并选择分摊方案后保存为草稿。随后可「按方案编制」生成计划，再「模拟下发」。");
        guide("如何按方案编制计划",
            new String[]{"怎么编制", "如何分摊", "按方案编制", "生成计划", "怎么分摊"},
            "路径：【电网调控需求】选中一条草稿/需求 →「按方案编制」。系统按方案模式（均衡/工业优先/储能优先等）把目标 MW 分摊到各户号，并生成多条调控计划。编制后状态变为「已编制」。");
        guide("如何模拟下发与查看执行",
            new String[]{"怎么下发", "模拟下发", "如何执行", "执行监测", "怎么看执行"},
            "路径：【电网调控需求】对已编制需求点「模拟下发」；再到【调控计划】或【执行监测】查看各点位目标与执行结果。当前为 SIM 仿真，不连真实设备。");
        guide("如何登记户号与设备",
            new String[]{"怎么加户号", "登记设备", "户号资源", "怎么加表", "设备明细"},
            "路径：先【聚合用户】建客户，再【户号资源】登记 Meter：资源类型、容量、设备细类（如中央空调）、设定温度/SOC、控制方式等。这些字段会被规则建议与服务助手引用。");
        guide("如何维护知识库",
            new String[]{"怎么加知识", "维护知识库", "知识条目", "怎么写经验", "电价知识"},
            "路径：【智能调控 → 知识库】新增条目。资源类型可选负荷/储能/光伏/充电（调控类），或「电价」（调优误差复盘类）。也可在【预测对比】对话中说「分析没问题」自动写入电价知识。");
        guide("规则建议和 AI 有什么区别",
            new String[]{"ai起什么作用", "AI作用", "为什么用AI", "规则和AI", "纯编程", "耗电高就关", "规则建议和AI"},
            "「耗电高就关 / 有需求就开」这类阈值开关，纯编程规则即可，不应包装成 AI。本系统把 AI 定位为【服务助手】：解释名词、指引运维路径、结合知识库回答调控常识。另有【调控规则建议】模块，明确标注为 KB-Rule 规则引擎，负责按分摊目标给出温度/功率等参数模板，与服务助手分工清晰。");
        guide("调峰和调频的核心区别",
            new String[]{"调峰", "调频", "削峰和调频", "峰和频", "辅助服务区别", "调峰调频"},
            "【调峰 vs 调频】虚拟电厂参与电网辅助服务时，二者核心区别如下：\n"
                + "1) 目标不同：调峰是削峰填谷、平衡时段供需；调频是稳住系统频率（或跟踪 AGC）。\n"
                + "2) 时间尺度：调峰多为约定时段内的分钟～小时级调节；调频要求秒级～分钟级快速响应。\n"
                + "3) 调节形态：调峰偏「电量/时段曲线」执行（如 96 点下调计划）；调频偏「功率跟踪」连续微调。\n"
                + "4) 资源与通讯：调峰可用空调限功率、有序充电、储能放电等；调频更依赖储能等快速资源，且对 REMOTE 可控与低时延要求更高。\n"
                + "5) 本系统定位：当前演示链路（电网需求 → 方案分摊 → 模拟下发）主要覆盖调峰/削峰场景，未接入真实调频市场出清与 AGC。");
        guide("价格型和激励型需求响应的差异",
            new String[]{"价格型和激励", "激励型和价格", "价格型需求响应", "激励型需求响应",
                "价格型与激励型", "激励型与价格型", "需求响应区别", "需求响应差异", "DR类型", "两种需求响应"},
            "【价格型 vs 激励型需求响应】\n"
                + "1) 驱动不同：价格型靠电价信号（峰谷/分时/实时电价）引导用户自发调整；激励型靠合同邀约与补贴/考核，用户按指令响应。\n"
                + "2) 决策主体：价格型由用户根据电价自行决定减多少；激励型由电网/虚拟电厂下发目标时段与容量，用户执行。\n"
                + "3) 结算方式：价格型体现在电费账单（用多少、何时用）；激励型按响应电量/容量发补贴，偏差可能考核。\n"
                + "4) 与本系统关系：【电网调控需求 → 方案分摊 → 模拟下发】更接近激励型（有明确下调 MW 与执行核对）；【气象电价/收益测算】可辅助理解价格信号，但未单独做价格型市场出清。");
        guide("虚拟电厂电力市场申报主要风险",
            new String[]{"申报风险", "市场风险", "电力市场", "市场申报", "主要风险", "哪些风险", "申报考虑"},
            "【虚拟电厂电力市场申报：主要风险】\n"
                + "1) 容量高估风险：按额定/理论潜力申报，未扣减舒适约束、SOC、同时率、控制方式，实际调不下来 → 执行偏差与考核。\n"
                + "2) 执行与通讯风险：LOCAL/半自动资源、通道中断或时延，导致无法按出清/指令到位。\n"
                + "3) 基线与计量风险：基线核定、分时计量口径不清，响应量认定争议，影响收益与考核。\n"
                + "4) 价格/出清不确定性：现货或需求响应出清价格波动，收益不及预期；需结合【气象电价/预测对比】看峰谷与误差。\n"
                + "5) 用户舒适与生产约束：过度压负荷引发投诉或工艺中断，后续可调意愿下降。\n"
                + "6) 合规与结算风险：资质、合同条款、补贴与考核规则变化。\n"
                + "本系统建议：先在【可调能力】按 96 点报实际可用量 → 用【电网调控需求/方案】做分摊与模拟下发核对 →【收益测算】看激励与违约，再谈真实市场申报。");
        guide("系统整体操作流程",
            new String[]{"怎么用", "操作流程", "演示流程", "从哪开始", "完整流程"},
            "推荐演示链路：①聚合用户/户号资源登记 → ②可调能力申报（可选）→ ③建调控方案 → ④电网调控需求 → ⑤按方案编制 → ⑥模拟下发 → ⑦执行监测/收益测算。名词不懂时打开【服务助手】提问；需要设备侧参数模板时用【调控规则建议】。");
        guide("菜单导航总览",
            new String[]{"有哪些菜单", "功能在哪", "模块介绍", "导航"},
            "主要菜单：聚合用户、户号资源、负荷曲线、可调能力、调控方案/需求/计划/监测、收益测算、运营驾驶舱；智能调控下含调控与电价知识库、调控规则建议、服务助手。");
    }

    private static void add(String name, String[] aliases, String meaning)
    {
        TERMS.add(new Term(name, aliases, meaning));
    }

    private static void guide(String title, String[] triggers, String answer)
    {
        GUIDES.add(new Guide(title, triggers, answer));
    }

    public static List<Term> all()
    {
        return TERMS;
    }

    public static List<Guide> guides()
    {
        return GUIDES;
    }

    /** 最低分阈值：避免弱关键词误匹配。 */
    public static final int MIN_GUIDE_SCORE = 12;
    public static final int MIN_TERM_SCORE = 8;

    public static List<Map<String, String>> matchTerms(String question, int limit)
    {
        String q = question == null ? "" : question.trim().toLowerCase();
        List<Map<String, String>> hit = new ArrayList<>();
        if (q.isEmpty()) return hit;

        for (Term t : TERMS)
        {
            int score = scoreText(q, t.name, t.aliases, t.meaning);
            if (score >= MIN_TERM_SCORE)
            {
                Map<String, String> m = new LinkedHashMap<>();
                m.put("name", t.name);
                m.put("meaning", t.meaning);
                m.put("score", String.valueOf(score));
                hit.add(m);
            }
        }
        hit.sort((a, b) -> Integer.compare(Integer.parseInt(b.get("score")), Integer.parseInt(a.get("score"))));
        if (hit.size() > limit) return new ArrayList<>(hit.subList(0, limit));
        return hit;
    }

    public static List<Map<String, String>> matchGuides(String question, int limit)
    {
        String q = question == null ? "" : question.trim().toLowerCase();
        List<Map<String, String>> hit = new ArrayList<>();
        if (q.isEmpty()) return hit;

        boolean howtoIntent = q.contains("如何") || q.contains("怎么") || q.contains("怎样")
            || q.contains("步骤") || q.contains("路径") || q.contains("哪里") || q.contains("在哪");
        boolean whyIntent = q.contains("为什么") || q.contains("为何") || q.contains("原因")
            || q.contains("怎么会") || q.contains("为何会");
        boolean compareIntent = q.contains("区别") || q.contains("不同") || q.contains("差异")
            || q.contains("对比") || q.contains("差别") || q.contains("简述两者");

        for (Guide g : GUIDES)
        {
            int score = 0;
            boolean strongTrigger = false;
            int hitTriggers = 0;
            String titleLow = g.title.toLowerCase();
            if (q.contains(titleLow))
            {
                score += 20;
                strongTrigger = true;
            }
            for (String tr : g.triggers)
            {
                if (tr == null || tr.isEmpty()) continue;
                String tl = tr.toLowerCase();
                if (q.contains(tl))
                {
                    // 短触发词（≤2字）易误伤，权重更低
                    score += tl.length() <= 2 ? 6 : 15;
                    hitTriggers++;
                    if (tl.length() >= 3) strongTrigger = true;
                }
            }

            boolean howtoGuide = titleLow.startsWith("如何") || titleLow.contains("怎么")
                || titleLow.contains("维护") || titleLow.contains("登记") || titleLow.contains("导航")
                || titleLow.contains("流程");
            boolean whyGuide = titleLow.contains("为什么") || titleLow.contains("区别")
                || titleLow.contains("差异") || titleLow.contains("缩水");

            // 「如何xxx」类指引：必须有操作意图或强触发，禁止被「为什么/区别」类问题抢走
            if (howtoGuide && !whyGuide)
            {
                if (!strongTrigger && !howtoIntent)
                {
                    score = 0;
                }
                if ((whyIntent || compareIntent) && !strongTrigger)
                {
                    score = 0;
                }
            }
            // 关键/对比类指引：必须先有关键词命中，禁止「只要问了区别」就全表加分导致答非所问
            if (whyGuide)
            {
                if (score <= 0)
                {
                    continue;
                }
                if (whyIntent || compareIntent)
                {
                    score += 8;
                }
                // 对比题同时命中两个及以上触发词再加分（如「价格型」+「激励型」）
                if (compareIntent && hitTriggers >= 2)
                {
                    score += 20;
                    strongTrigger = true;
                }
                // 对比题若只有弱命中（无强触发且触发词不足），直接丢掉，避免误配「容量缩水」等
                if (compareIntent && !strongTrigger && hitTriggers < 2)
                {
                    score = 0;
                }
            }

            // 对比类「价格型/激励型」：必须同时出现两边，或明确「区别/差异」意图，避免只带「需求响应」就答错题
            if (titleLow.contains("价格型") && titleLow.contains("激励型"))
            {
                boolean bothSides = q.contains("价格型") && q.contains("激励型");
                boolean explicitDiff = (q.contains("区别") || q.contains("差异") || q.contains("对比") || q.contains("不同"))
                    && q.contains("需求响应");
                if (!bothSides && !explicitDiff)
                {
                    score = 0;
                }
            }

            if (score >= MIN_GUIDE_SCORE)
            {
                Map<String, String> m = new LinkedHashMap<>();
                m.put("title", g.title);
                m.put("answer", g.answer);
                m.put("score", String.valueOf(score));
                hit.add(m);
            }
        }
        hit.sort((a, b) -> Integer.compare(Integer.parseInt(b.get("score")), Integer.parseInt(a.get("score"))));
        if (hit.size() > limit) return new ArrayList<>(hit.subList(0, limit));
        return hit;
    }

    private static int scoreText(String q, String name, String[] aliases, String meaning)
    {
        int score = 0;
        String nameLow = name.toLowerCase();
        if (q.contains(nameLow)) score += 12;
        for (String a : aliases)
        {
            if (a != null && !a.isEmpty())
            {
                String al = a.toLowerCase();
                if (q.contains(al)) score += al.length() <= 2 ? 4 : 10;
            }
        }
        // 「虚拟电厂」出现在很多长问句里只是主语，非「什么是」类问题时降权，避免答非所问
        if ("虚拟电厂".equals(name) && score > 0 && !isDefinitionQuestion(q, nameLow))
        {
            score = Math.min(score, 4);
        }
        return score;
    }

    /** 是否在问某词的定义（什么是xxx / xxx是什么） */
    private static boolean isDefinitionQuestion(String q, String term)
    {
        if (q.contains("什么是" + term) || q.contains(term + "是什么") || q.contains(term + "指什么"))
        {
            return true;
        }
        if ((q.contains("什么是") || q.contains("是什么") || q.contains("啥是")) && q.length() <= 16)
        {
            return true;
        }
        return false;
    }
}
