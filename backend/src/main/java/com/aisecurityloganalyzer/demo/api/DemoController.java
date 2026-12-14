package com.aisecurityloganalyzer.demo.api;

import com.aisecurityloganalyzer.demo.application.DemoIngestionService;
import com.aisecurityloganalyzer.demo.application.DemoIngestionService.Receipt;
import com.aisecurityloganalyzer.demo.application.ImportRequest;
import com.aisecurityloganalyzer.auth.application.AccountPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.RequestHeader;
import com.aisecurityloganalyzer.log.model.SecurityEvent;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/demo")
class DemoController {

    private final DemoIngestionService service;

    DemoController(DemoIngestionService service) {
        this.service = service;
    }

    @PostMapping(path = "/sources/{sourceKey}/ssh-failures", consumes = MediaType.APPLICATION_JSON_VALUE)
    Receipt importFailures(
            @AuthenticationPrincipal AccountPrincipal actor,
            @RequestHeader(value="Idempotency-Key", required=false) String key,
            @PathVariable @Pattern(regexp = "[a-z0-9][a-z0-9_-]{0,79}") String sourceKey,
            @Valid @RequestBody Batch batch
    ) {
        // Conflicting copies of an external ID must not make the first line win.
        var first = new HashMap<String, SshFailure>();
        var conflicts = new HashSet<String>();
        for (var event : batch.events()) {
            String id = event.externalEventId();
            if (id != null && !first.computeIfAbsent(id, ignored -> event).equals(event)) conflicts.add(id);
        }
        return service.importEvents(actor, sourceKey, ImportRequest.of("ssh-failures", key, batch.events()),
                batch.events().size(), batch.events().stream()
                .filter(event -> !conflicts.contains(event.externalEventId()))
                .map(event -> new SecurityEvent(event.externalEventId(), event.eventTime(), event.sourceIp(),
                        SecurityEvent.Type.AUTH_FAILURE))
                .toList());
    }

    @GetMapping("/batches/{id}")
    Receipt status(@AuthenticationPrincipal AccountPrincipal actor, @PathVariable UUID id) {
        return service.status(actor, id);
    }

    @PostMapping("/batches/{id}/retry")
    Receipt retry(@AuthenticationPrincipal AccountPrincipal actor, @PathVariable UUID id) {
        return service.retry(actor, id);
    }

    record Batch(@NotEmpty @Size(max = 100) List<@NotNull @Valid SshFailure> events) {
    }
}
