package com.ruoyi.system.service.support;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.ruoyi.system.service.IVppLoadService;

/**
 * Quartz/cron bean: call vppLoadTask.ensureToday from System Monitor -> Job.
 * Query APIs also auto-fill missing SIM; this pre-writes today's curves when idle.
 */
@Component("vppLoadTask")
public class VppLoadTask
{
    private static final Logger log = LoggerFactory.getLogger(VppLoadTask.class);

    @Autowired
    private IVppLoadService loadService;

    public void ensureToday()
    {
        int n = loadService.ensureTodayForAllMeters();
        log.info("VPP auto SIM today: new point rows={}", n);
    }
}