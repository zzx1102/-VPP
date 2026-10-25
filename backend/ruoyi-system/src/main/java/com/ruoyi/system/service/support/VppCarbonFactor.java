package com.ruoyi.system.service.support;

import java.math.BigDecimal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.service.ISysConfigService;

/**
 * 电网排放因子唯一取值入口。
 *
 * 为什么要抽出来：调控成绩单（VppControlServiceImpl）与碳排页（VppCarbonServiceImpl）
 * 各自算一遍 tCO2，如果两处用不同常量，同一个电量会算出两个减排量，答辩现场一对照就露馅。
 * 所以这里做成全系统唯一入口，两边都注入同一个 Bean。
 *
 * 取值顺序：sys_config 参数 vpp.carbon.factor → 解析失败/为空 → 回退 DEFAULT_FACTOR。
 */
@Component
public class VppCarbonFactor
{
    /** 系统参数键（sys_config.config_key） */
    public static final String CONFIG_KEY = "vpp.carbon.factor";
    /** 兜底值：华北区域电网排放因子示意值（教学用） */
    public static final BigDecimal DEFAULT_FACTOR = new BigDecimal("0.5703");
    /** 因子单位，前端直接展示，避免"这个 0.5703 是什么"被追问 */
    public static final String FACTOR_UNIT = "tCO2/MWh";
    /** 因子来源说明 */
    public static final String FACTOR_SOURCE = "华北区域电网公开排放因子（示意值，可在系统参数中替换）";

    @Autowired
    private ISysConfigService configService;

    /**
     * 当前生效的排放因子（tCO2/MWh）。
     * 读配置失败（未配参数、格式非法、非正数）一律静默回退默认值，不抛异常——
     * 因子不是主流程强依赖，不能因为它让成绩单打不开。
     */
    public BigDecimal factor()
    {
        try
        {
            String raw = configService == null ? null : configService.selectConfigByKey(CONFIG_KEY);
            if (StringUtils.isEmpty(raw))
            {
                return DEFAULT_FACTOR;
            }
            BigDecimal v = new BigDecimal(raw.trim());
            if (v.compareTo(BigDecimal.ZERO) <= 0)
            {
                return DEFAULT_FACTOR;
            }
            return v;
        }
        catch (Exception e)
        {
            return DEFAULT_FACTOR;
        }
    }
}
