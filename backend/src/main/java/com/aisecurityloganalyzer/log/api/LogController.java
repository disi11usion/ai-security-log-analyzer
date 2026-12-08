package com.aisecurityloganalyzer.log.api;

import com.aisecurityloganalyzer.common.IpLiteral;
import com.aisecurityloganalyzer.log.model.LogFilter;
import com.aisecurityloganalyzer.log.repository.LogRepository;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/demo")
class LogController {

    private final LogRepository logs;

    LogController(LogRepository logs) {
        this.logs = logs;
    }

    @GetMapping("/logs")
    LogPage list(
            @RequestParam(required = false) @Pattern(regexp = "[a-z0-9][a-z0-9_-]{0,79}") String sourceKey,
            @RequestParam(required = false) String sourceIp,
            @RequestParam(required = false) @Pattern(regexp = "AUTH_FAILURE|AUTH_SUCCESS|HTTP_REQUEST") String eventType,
            @RequestParam(required = false) @Pattern(regexp = "[A-Z][A-Z0-9_-]{0,31}") String httpMethod,
            @RequestParam(required = false) @Min(100) @Max(599) Integer httpStatus,
            @RequestParam(required = false) @Pattern(regexp = "[/A-Za-z0-9:._*-]{1,256}") String requestPath,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size
    ) {
        if (sourceIp != null && !IpLiteral.isValid(sourceIp)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid source IP address");
        }
        validateTimestamp(from);
        validateTimestamp(to);
        if (from != null && to != null && !from.isBefore(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "from must be before to");
        }

        var filter = new LogFilter(sourceKey, sourceIp, eventType, httpMethod, httpStatus, requestPath, from, to);
        var rows = logs.list(filter, size + 1, (long) page * size);
        boolean hasNext = rows.size() > size;
        return new LogPage(hasNext ? rows.subList(0, size) : rows, page, size, hasNext);
    }

    private static void validateTimestamp(OffsetDateTime timestamp) {
        if (timestamp != null && (timestamp.getYear() < 1 || timestamp.getYear() > 9999)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Timestamp year must be between 1 and 9999");
        }
    }

    @GetMapping("/logs/{id}")
    ResponseEntity<LogRepository.LogEntry> detail(@PathVariable UUID id) {
        return ResponseEntity.of(logs.find(id));
    }

    @GetMapping("/log-sources")
    List<LogRepository.LogSource> sources() {
        return logs.listSources();
    }

    record LogPage(List<LogRepository.LogEntry> items, int page, int size, boolean hasNext) { }
}
