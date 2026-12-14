package com.aisecurityloganalyzer.common;

import com.aisecurityloganalyzer.SecurityLogAnalyzerApplication;
import com.aisecurityloganalyzer.analysis.application.RenewalChecks;
import com.aisecurityloganalyzer.analysis.repository.AnalysisRenewal;
import com.zaxxer.hikari.HikariDataSource;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.Filter;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.task.AsyncTaskExecutor;

import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Runs only from check-core against a disposable database and a loopback Tomcat. */
public class RuntimeChecks {
    private final AtomicBoolean virtualRequest = new AtomicBoolean();

    @Bean
    Filter requestProbe() {
        return (request, response, chain) -> {
            virtualRequest.set(Thread.currentThread().isVirtual());
            chain.doFilter(request, response);
        };
    }

    public static void main(String[] args) throws Exception {
        WorkerLifecycle workers;
        try (var context = new SpringApplicationBuilder(SecurityLogAnalyzerApplication.class, RuntimeChecks.class)
                .run("--server.port=0", "--server.address=127.0.0.1")) {
            workers = context.getBean(WorkerLifecycle.class);
            var pools = context.getBeansOfType(WorkerPool.class);
            if (!workers.accepting() || pools.size() != 4) {
                throw new AssertionError("Missing ready workers");
            }
            // A flat Maven classpath can mask a missing Boot nested-JAR context loader.
            var resource = new FutureTask<>(() -> Thread.currentThread().isVirtual()
                    && !new SqlLoader(new DefaultResourceLoader()).load("detection/claim.sql").isBlank());
            var probe = pools.values().iterator().next().newPoll(resource);
            probe.start();
            if (!resource.get(5, TimeUnit.SECONDS)) throw new AssertionError("Missing worker SQL");
            probe.join();
            var executor = context.getBean("applicationTaskExecutor", AsyncTaskExecutor.class);
            if (!executor.submit(() -> Thread.currentThread().isVirtual()).get(5, TimeUnit.SECONDS)) {
                throw new AssertionError("Default executor used a platform thread");
            }
            String port = context.getEnvironment().getRequiredProperty("local.server.port");
            var uri = URI.create("http://127.0.0.1:" + port + "/api/v1/auth/csrf");
            var http = (HttpURLConnection) uri.toURL().openConnection(Proxy.NO_PROXY);
            http.setConnectTimeout(5000);
            http.setReadTimeout(5000);
            try {
                if (http.getResponseCode() != 200 || !context.getBean(RuntimeChecks.class).virtualRequest.get()) {
                    throw new AssertionError("Expected a virtual request thread");
                }
            } finally {
                http.disconnect();
            }
            var registry = context.getBean(MeterRegistry.class);
            if (registry.get("worker.active").gauges().size() != 4
                    || registry.get("worker.queue.pending").gauges().size() != 4
                    || registry.get("worker.queue.pending").tag("workload", "analysis").gauge().value() != 0
                    || registry.get("provider.active").tag("kind", "embedding").gauge().value() != 0) {
                throw new AssertionError("Missing or invalid workload gauges");
            }
            // Quiesce the claimers before deliberately expiring the synthetic row.
            workers.stop();
            RenewalChecks.verify(context.getBean(HikariDataSource.class), context.getBean(AnalysisRenewal.class));
            if (registry.get("analysis.renewal").tag("outcome", "lost").counter().count() != 3
                    || registry.get("analysis.renewal").tag("outcome", "unavailable").counter().count() != 1
                    || registry.get("analysis.renewal").tag("outcome", "renewed").counter().count() < 3
                    || registry.get("hikaricp.connections.acquire").timers().size() != 2) {
                throw new AssertionError("Missing lease or pool metrics");
            }
        }
        if (workers.isRunning()) throw new AssertionError("Workers still running");
        System.out.println("REV004_WEB_PASS");
    }
}
