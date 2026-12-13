package com.aisecurityloganalyzer.evaluation.cloudflare;

import com.aisecurityloganalyzer.model.cloudflare.Scenario;

import com.aisecurityloganalyzer.analysis.application.CloudflareChatProbe;
import com.aisecurityloganalyzer.knowledge.embedding.CloudflareEmbeddingPort;
import com.aisecurityloganalyzer.knowledge.model.Retrieval.Space;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/** One closed scenario per invocation, no automatic retries or fallback. */
final class ProbeExecutor {
    private static final Logger LOG = LoggerFactory.getLogger(ProbeExecutor.class);
    private final CloudflareLedger ledger;
    private final Transport transport;

    interface Transport {
        byte[] send(Scenario scenario, UUID attempt, byte[] body);
    }

    ProbeExecutor(CloudflareLedger ledger, Transport transport) {
        this.ledger = ledger;
        this.transport = transport;
    }

    void run(UUID approval, Scenario scenario, Space space) {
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

            public byte[] apply(byte[] body) {
                scenario.checkSize(body.length);
                if (sending || Thread.currentThread().isInterrupted()) throw new IllegalStateException();
                phase = "MARK_SENDING";
                ledger.sending(id);
                sending = true;
                phase = "TRANSPORT";
                byte[] response;
                try {
                    response = transport.send(scenario, id, body);
                } catch (RuntimeException failure) {
                    String code = failure instanceof CloudflareTransport.Failure http ? http.error.name() : "IO";
                    ledger.unknown(id, code);
                    LOG.warn("Cloudflare attempt={} outcome={}", id, code);
                    throw new IllegalStateException("Cloudflare transport failed");
                }
                phase = "RECEIPT";
                Optional<Receipt> parsed;
                try {
                    parsed = Receipt.parse(scenario, response);
                } catch (Receipt.InvalidReceipt invalid) {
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
                ledger.settle(id, scenario, receipt);
                if (receipt.exceeds(scenario)) {
                    LOG.warn("Cloudflare attempt={} outcome=OVERRUN", id);
                    throw new IllegalStateException("Usage review required");
                }
                phase = "VALIDATION";
                return response;
            }
        }
        var exchange = new Exchange();
        try {
            if (scenario.output == 0) new CloudflareEmbeddingPort(scenario, exchange).probe(space);
            else CloudflareChatProbe.run(scenario, exchange);
        } catch (RuntimeException error) {
            if (!exchange.sending) ledger.release(id);
            if ("VALIDATION".equals(exchange.phase)) ledger.business(id, false);
            LOG.warn("Cloudflare attempt={} failed phase={}", id, exchange.phase);
            throw new IllegalStateException("Synthetic evaluation failed. Inspect usage by attempt ID");
        } finally {
            LOG.info("Cloudflare attempt={} scenario={} elapsedMs={}", id, scenario, (System.nanoTime()-started)/1_000_000);
        }
        ledger.business(id, true);
        if (exchange.pendingUsage) {
            LOG.warn("Cloudflare attempt={} vectors validated, usage pending reconciliation", id);
            throw new IllegalStateException("Embedding usage review required before continuing");
        }
    }
}
