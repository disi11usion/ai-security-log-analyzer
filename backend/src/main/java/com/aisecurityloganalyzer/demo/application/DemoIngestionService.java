package com.aisecurityloganalyzer.demo.application;

import com.aisecurityloganalyzer.auth.application.AccountPrincipal;
import com.aisecurityloganalyzer.demo.repository.IngestBatchRepository;
import com.aisecurityloganalyzer.demo.repository.IngestBatchRepository.Receipt;
import com.aisecurityloganalyzer.detection.model.DetectionRule;
import com.aisecurityloganalyzer.demo.repository.LogSourceRepository;
import com.aisecurityloganalyzer.log.model.SecurityEvent;
import com.aisecurityloganalyzer.log.repository.SecurityEventRepository;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
public class DemoIngestionService {

    private final LogSourceRepository sources;
    private final SecurityEventRepository events;
    private final IngestBatchRepository batches;

    DemoIngestionService(LogSourceRepository sources, SecurityEventRepository events, IngestBatchRepository batches) {
        this.sources = sources;
        this.events = events;
        this.batches = batches;
    }

    @Transactional
    public Receipt importEvents(AccountPrincipal actor, String sourceKey, ImportRequest request,
                                int received, List<SecurityEvent> batch) {
        authorize(actor, false);
        UUID source = sources.ensureAndLock(sourceKey);
        if (request.key() != null) {
            var existing = batches.find(actor.id(),request.route(),source,request.key());
            if (existing.isPresent()) {
                if (!request.digest().equals(existing.get().digest())) throw new ResponseStatusException(HttpStatus.CONFLICT);
                return read(actor,existing.get().id());
            }
        }
        long seq = batches.allocate(source);
        UUID id = batches.receive(source,seq,actor.id(),request.route(),request.key(),request.digest(),received,batch.size());
        int accepted = 0;
        for (var event : batch) {
            if (events.insert(source, id, event)) accepted++;
        }
        if (batches.recordCounts(id,accepted,batch.size()-accepted) != 1
                || batches.enqueue(id,source,seq,DetectionRule.VERSION) != 1) {
            throw new IllegalStateException("Incomplete receipt");
        }
        return read(actor, id);
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public Receipt status(AccountPrincipal actor, UUID id) {
        if (!batches.authorized(actor.id(),actor.version(),false,false))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return read(actor, id);
    }

    private Receipt read(AccountPrincipal actor, UUID id) {
        boolean admin = actor.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        return batches.read(actor.id(),admin,id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private void authorize(AccountPrincipal actor, boolean admin) {
        if (!batches.authorized(actor.id(),actor.version(),admin,true))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    @Transactional
    public Receipt retry(AccountPrincipal actor, UUID id) {
        authorize(actor, true);
        UUID source = batches.source(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        long head = batches.lockHead(source);
        if (batches.retry(id,head,actor.id()) != 1 || batches.unblock(source) != 1)
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        return read(actor, id);
    }
}
