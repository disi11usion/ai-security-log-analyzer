package com.aisecurityloganalyzer.evaluation.cloudflare;

import com.aisecurityloganalyzer.model.cloudflare.Scenario;

import com.aisecurityloganalyzer.analysis.application.CloudflareChatProbe;
import com.aisecurityloganalyzer.analysis.application.SshReview;
import com.aisecurityloganalyzer.knowledge.embedding.CloudflareEmbeddingPort;
import com.aisecurityloganalyzer.knowledge.model.Retrieval.Space;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/** One closed scenario per invocation, no automatic retries or fallback. */
final class ProbeExecutor {
    private static final Logger LOG = LoggerFactory.getLogger(ProbeExecutor.class);
    private final CloudflareLedger ledger;
    private final Transport transport;
    private final ChatCapture capture;

    interface Transport {
        byte[] send(Scenario scenario, UUID attempt, byte[] body);
    }

    ProbeExecutor(CloudflareLedger ledger, Transport transport) {
        this(ledger, transport, ChatCapture.OFF);
    }

    ProbeExecutor(CloudflareLedger ledger, Transport transport, ChatCapture capture) {
        this.capture = capture;
        this.ledger = ledger;
        this.transport = transport;
    }

    SshReview run(UUID approval, Scenario scenario, Space space) {
        UUID id;
        try {
            id = ledger.reserve(approval, scenario);
        } catch (CloudflareLedger.Denied denied) {
            LOG.warn("Cloudflare scenario={} outcome=ADMISSION_DENIED", scenario);
            throw denied;
        }
        long started = System.nanoTime();
        class Exchange implements Function<byte[], byte[]> {
            boolean sending;
            String phase = "PREPARE";
            boolean pendingUsage;
            int status;
            byte[] response;
            Receipt usage;
            String result = "FAILED";
            List<String> missing = List.of();
            int extraCount;
            boolean wrapper;

            public byte[] apply(byte[] body) {
                scenario.checkSize(body.length);
                if (sending || Thread.currentThread().isInterrupted()) throw new IllegalStateException();
                phase = "MARK_SENDING";
                ledger.sending(id);
                sending = true;
                phase = "TRANSPORT";
                try {
                    response = transport.send(scenario, id, body);
                    status = 200;
                } catch (RuntimeException failure) {
                    String code = failure instanceof CloudflareTransport.Failure http ? http.error.name() : "IO";
                    if (failure instanceof CloudflareTransport.Failure http) {
                        status = http.status;
                        response = http.body;
                    }
                    result = "HTTP_FAILURE_" + code;
                    ledger.unknown(id, code);
                    LOG.warn("Cloudflare attempt={} outcome={}", id, code);
                    throw new IllegalStateException("Cloudflare transport failed");
                }
                phase = "RECEIPT";
                Optional<Receipt> parsed;
                try {
                    parsed = Receipt.parse(scenario, response);
                } catch (Receipt.InvalidReceipt invalid) {
                    result = "INVALID_RECEIPT";
                    ledger.unknown(id, "INVALID_RECEIPT");
                    throw invalid;
                }
                if (parsed.isEmpty()) {
                    ledger.unknown(id, "EMBEDDING_USAGE_MISSING");
                    pendingUsage = true;
                    phase = "VALIDATION";
                    return response;
                }
                phase = "SETTLEMENT";
                var receipt = parsed.orElseThrow();
                usage = receipt;
                ledger.settle(id, scenario, receipt);
                if (receipt.exceeds(scenario)) {
                    result = "OVERRUN";
                    throw new IllegalStateException("Usage review required");
                }
                phase = "VALIDATION";
                return response;
            }
        }
        var exchange = new Exchange();
        SshReview review = null;
        try {
            if (scenario.output == 0) new CloudflareEmbeddingPort(scenario, exchange).probe(space);
            else review = CloudflareChatProbe.run(scenario, exchange);
            exchange.phase = "BUSINESS_RECORD";
            ledger.business(id, true);
            exchange.result = "VALID";
            exchange.phase = "COMPLETE";
        } catch (RuntimeException error) {
            if (error instanceof CloudflareChatProbe.Rejected rejected) {
                exchange.result = rejected.code;
                exchange.missing = rejected.missing;
                exchange.extraCount = rejected.extraCount;
                exchange.wrapper = rejected.templateWrapper;
            }
            if (!exchange.sending) ledger.release(id);
            if ("VALIDATION".equals(exchange.phase)) ledger.business(id, false);
            if (error instanceof CloudflareChatProbe.Rejected rejected) exchange.phase = rejected.stage;
            LOG.warn("attempt={} stage={} code={} missing={} extraCount={} wrapper={}",
                    id, exchange.phase, exchange.result, exchange.missing, exchange.extraCount, exchange.wrapper);
            throw new IllegalStateException("Synthetic evaluation failed. Inspect usage by attempt ID");
        } finally {
            long elapsed = (System.nanoTime() - started) / 1_000_000;
            LOG.info("attempt={} model={} prompt={} elapsedMs={}", id, scenario.model(), scenario.prompt, elapsed);
            if (capture != ChatCapture.OFF && scenario.output > 0 && exchange.response != null) {
                var usage = exchange.usage;
                capture.save(new ChatCapture.Metadata(id, approval, scenario.model(), scenario.prompt, exchange.status,
                        usage, usage == null ? null : scenario.neurons(usage.input(), usage.output()), elapsed,
                        exchange.phase, exchange.result, exchange.missing, exchange.extraCount, exchange.wrapper), exchange.response);
            }
        }
        if (exchange.pendingUsage) {
            LOG.warn("Cloudflare attempt={} vectors validated, usage pending reconciliation", id);
            throw new IllegalStateException("Embedding usage review required before continuing");
        }
        return review;
    }
}
