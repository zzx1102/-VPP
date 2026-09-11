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
        add("削峰", new String[]{"下调", "peak", "PEAK_DOWN"},
            "高峰时段降低用电（或放电支撑），减轻电网压力。常见动作：空调上调设定温度、限功率充电、储能放电。");
        add("填谷", new String[]{"上调", "valley", "VALLEY_UP"},
            "低谷时段提高用电或充电，消化富余电力。本演示以削峰场景为主。");
        add("电网调控需求", new String[]{"调控需求", "需求", "demand"},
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
        add("可调能力", new String[]{"能力申报", "flex", "上下调"},
            "户号按 96 点申报各时段可上调/下调 MW。提交后，「按方案编制」优先用申报做分摊，计划明细各点目标也不会超过该点申报下调。");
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
        add("知识库", new String[]{"KB", "调控知识库"},
            "沉淀空调调温、储能放电、有序充电等经验条目。服务助手检索后用于运维问答；规则建议模块也会引用。");
        add("服务助手", new String[]{"运维助手", "名词解释", "问答", "AI助手"},
            "聊天式问答入口：解释本系统名词、指引菜单用法与运维步骤；也可结合知识库回答调控常识。这是本系统的 AI 能力定位，不是简单的「耗电高就关」。");
        add("调控规则建议", new String[]{"规则建议", "调控建议", "AI调控助手"},
            "选定电网需求后，按户号分摊与知识库模板输出可执行参数建议（规则引擎 KB-Rule-v1）。属于确定性编程逻辑，与服务助手的运维问答互补。");
        add("运营驾驶舱", new String[]{"驾驶舱", "cockpit", "大屏"},
            "汇总 KPI、负荷趋势、资源分布的运营总览大屏。");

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
            new String[]{"怎么加知识", "维护知识库", "知识条目", "怎么写经验"},
            "路径：【智能调控 → 调控知识库】新增条目：标题、资源类型、动作码、摘要与正文。服务助手运维问答与规则建议都会检索这些条目。");
        guide("规则建议和 AI 有什么区别",
            new String[]{"ai起什么作用", "AI作用", "为什么用AI", "规则和AI", "纯编程", "耗电高就关"},
            "「耗电高就关 / 有需求就开」这类阈值开关，纯编程规则即可，不应包装成 AI。本系统把 AI 定位为【服务助手】：解释名词、指引运维路径、结合知识库回答调控常识。另有【调控规则建议】模块，明确标注为 KB-Rule 规则引擎，负责按分摊目标给出温度/功率等参数模板，与服务助手分工清晰。");
        guide("系统整体操作流程",
            new String[]{"怎么用", "操作流程", "演示流程", "从哪开始", "完整流程"},
            "推荐演示链路：①聚合用户/户号资源登记 → ②可调能力申报（可选）→ ③建调控方案 → ④电网调控需求 → ⑤按方案编制 → ⑥模拟下发 → ⑦执行监测/收益测算。名词不懂时打开【服务助手】提问；需要设备侧参数模板时用【调控规则建议】。");
        guide("菜单导航总览",
            new String[]{"有哪些菜单", "功能在哪", "模块介绍", "导航"},
            "主要菜单：聚合用户、户号资源、负荷曲线、可调能力、调控方案/需求/计划/监测、收益测算、运营驾驶舱；智能调控下含知识库、调控规则建议、服务助手。");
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

    public static List<Map<String, String>> matchTerms(String question, int limit)
    {
        String q = question == null ? "" : question.trim().toLowerCase();
        List<Map<String, String>> hit = new ArrayList<>();
        if (q.isEmpty()) return hit;

        for (Term t : TERMS)
        {
            int score = scoreText(q, t.name, t.aliases, t.meaning);
            if (score > 0)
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

        for (Guide g : GUIDES)
        {
            int score = 0;
            String titleLow = g.title.toLowerCase();
            if (q.contains(titleLow) || titleLow.contains(q)) score += 12;
            for (String tr : g.triggers)
            {
                if (tr == null || tr.isEmpty()) continue;
                String tl = tr.toLowerCase();
                if (q.contains(tl) || tl.contains(q)) score += 10;
                for (String token : tokens(q))
                {
                    if (token.length() < 2) continue;
                    if (tl.contains(token) || g.answer.contains(token)) score += 2;
                }
            }
            if (score > 0)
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
        if (q.contains(nameLow) || nameLow.contains(q)) score += 10;
        for (String a : aliases)
        {
            if (a != null && !a.isEmpty())
            {
                String al = a.toLowerCase();
                if (q.contains(al) || al.contains(q)) score += 8;
            }
        }
        if (score == 0)
        {
            for (String token : tokens(q))
            {
                if (token.length() < 2) continue;
                if (name.contains(token) || (meaning != null && meaning.contains(token))) score += 2;
                for (String a : aliases)
                {
                    if (a != null && a.toLowerCase().contains(token)) score += 2;
                }
            }
        }
        return score;
    }

    private static String[] tokens(String q)
    {
        return q.split("[\\s,，、?？！!；;]+");
    }
}
