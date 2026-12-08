package com.aisecurityloganalyzer.demo.api;

import com.aisecurityloganalyzer.demo.application.DemoIngestionService;
import com.aisecurityloganalyzer.log.model.SecurityEvent;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.List;

@RestController
@RequestMapping("/api/v1/demo")
class DemoController {

    private final DemoIngestionService service;

    DemoController(DemoIngestionService service) {
        this.service = service;
    }

    @PostMapping(path = "/sources/{sourceKey}/ssh-failures", consumes = MediaType.APPLICATION_JSON_VALUE)
    DemoIngestionService.ImportResult importFailures(
            @PathVariable @Pattern(regexp = "[a-z0-9][a-z0-9_-]{0,79}") String sourceKey,
            @Valid @RequestBody Batch batch
    ) {
        return service.importEvents(sourceKey, batch.events().stream()
                .map(event -> new SecurityEvent(event.externalEventId(), event.eventTime(), event.sourceIp(),
                        SecurityEvent.Type.AUTH_FAILURE))
                .toList());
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
