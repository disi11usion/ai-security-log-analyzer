package com.aisecurityloganalyzer.common;

import com.aisecurityloganalyzer.SecurityLogAnalyzerApplication;
import com.sun.management.OperatingSystemMXBean;
import com.zaxxer.hikari.HikariDataSource;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.boot.SpringApplication;

import java.lang.management.ManagementFactory;
import java.util.concurrent.TimeUnit;

/** Test classpath only. The parent samples these counters and terminates the process via SIGTERM. */
public final class BenchmarkProbe {
    public static void main(String[] args) throws Exception {
        var context = SpringApplication.run(SecurityLogAnalyzerApplication.class,
                "--server.address=127.0.0.1", "--server.port=0");
        var ds = context.getBean(HikariDataSource.class);
        if (ds.getMetricRegistry() == null) ds.setMetricRegistry(new SimpleMeterRegistry());
        var registry = (MeterRegistry) ds.getMetricRegistry();
        var os = (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
        System.out.println("PORT " + context.getEnvironment().getRequiredProperty("local.server.port"));
        while (context.isActive()) {
            var timer = registry.find("hikaricp.connections.acquire").tag("pool", ds.getPoolName()).timer();
            if (timer != null) {
                System.out.printf("SAMPLE %d %d %d %d%n", os.getProcessCpuTime(),
                        ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed(),
                        timer.count(), (long) timer.totalTime(TimeUnit.NANOSECONDS));
            }
            Thread.sleep(500);
        }
    }
}
