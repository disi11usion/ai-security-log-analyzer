package com.aisecurityloganalyzer.demo.api;

import com.aisecurityloganalyzer.demo.application.SshDemoService;
import com.aisecurityloganalyzer.demo.model.SshAlert;
import com.aisecurityloganalyzer.demo.model.SshEvent;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/demo")
class DemoController {

    private final SshDemoService service;

    DemoController(SshDemoService service) {
        this.service = service;
    }

    @PostMapping(path = "/sources/{sourceKey}/ssh-failures", consumes = MediaType.APPLICATION_JSON_VALUE)
    SshDemoService.ImportResult importFailures(
            @PathVariable @Pattern(regexp = "[a-z0-9][a-z0-9_-]{0,79}") String sourceKey,
            @Valid @RequestBody Batch batch
    ) {
        return service.importEvents(sourceKey, batch.events().stream()
                .map(event -> new SshEvent(event.externalEventId(), event.eventTime(), event.sourceIp(),
                        SshEvent.Type.AUTH_FAILURE))
                .toList());
    }

    @GetMapping("/alerts")
    List<SshAlert> alerts() {
        return service.alerts();
    }

    @GetMapping("/alerts/{id}")
    ResponseEntity<SshDemoService.AlertDetails> alert(@PathVariable UUID id) {
        return ResponseEntity.of(service.alert(id));
    }

    @ExceptionHandler(DataAccessException.class)
    ProblemDetail invalidAddress(DataAccessException exception) {
        if (exception.getMostSpecificCause() instanceof SQLException sqlException
                && "22P02".equals(sqlException.getSQLState())) {
            return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid source IP address.");
        }
        throw exception;
    }

    record Batch(@NotEmpty @Size(max = 100) List<@NotNull @Valid SshFailure> events) {
    }
}
