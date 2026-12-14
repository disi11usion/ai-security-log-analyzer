package com.aisecurityloganalyzer.demo.api;

import com.aisecurityloganalyzer.demo.application.DemoIngestionService;
import com.aisecurityloganalyzer.demo.application.DemoIngestionService.Receipt;
import com.aisecurityloganalyzer.demo.application.ImportRequest;
import com.aisecurityloganalyzer.auth.application.AccountPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.RequestHeader;
import com.aisecurityloganalyzer.demo.ingestion.NginxCombinedParser;
import com.aisecurityloganalyzer.demo.ingestion.SshTextParser;
import com.aisecurityloganalyzer.log.model.SecurityEvent;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

@RestController
@RequestMapping("/api/v1/demo/sources")
class TextImportController {

    private static final int MAX_BYTES = 64 * 1024;
    private static final int MAX_LINES = 100;

    private final DemoIngestionService service;

    TextImportController(DemoIngestionService service) {
        this.service = service;
    }

    @PostMapping(path = "/{sourceKey}/ssh-text", consumes = MediaType.TEXT_PLAIN_VALUE)
    TextReceipt importText(
            @AuthenticationPrincipal AccountPrincipal actor,
            @RequestHeader(value="Idempotency-Key", required=false) String key,
            @PathVariable @Pattern(regexp = "[a-z0-9][a-z0-9_-]{0,79}") String sourceKey,
            @RequestParam(required = false) @Min(1970) @Max(9999) Integer year,
            @RequestParam(required = false) @Size(max = 64) String zone,
            HttpServletRequest request
    ) throws IOException {
        ZoneId sourceZone = parseZone(zone);
        String text = readText(request);
        ParsedBatch batch = parseBatch(text, line -> SshTextParser.parse(line, year, sourceZone));
        var result = service.importEvents(actor, sourceKey, ImportRequest.of("ssh-text", key, year, zone, text),
                batch.total(), batch.events());
        return new TextReceipt(result, batch.errors(), List.of());
    }

    @PostMapping(path = "/{sourceKey}/nginx-text", consumes = MediaType.TEXT_PLAIN_VALUE)
    TextReceipt importNginx(
            @AuthenticationPrincipal AccountPrincipal actor,
            @RequestHeader(value="Idempotency-Key", required=false) String key,
            @PathVariable @Pattern(regexp = "[a-z0-9][a-z0-9_-]{0,79}") String sourceKey,
            HttpServletRequest request
    ) throws IOException {
        String text = readText(request);
        ParsedBatch batch = parseBatch(text, NginxCombinedParser::parse);
        var result = service.importEvents(actor, sourceKey, ImportRequest.of("nginx-text", key, text),
                batch.total(), batch.events());
        var preview = batch.events().stream().limit(10)
                .map(event -> new HttpPreview(event.eventTime(), event.sourceIp(), event.http()))
                .toList();
        return new TextReceipt(result, batch.errors(), preview);
    }

    private static ParsedBatch parseBatch(String text, Function<String, SecurityEvent> parser)
            throws IOException {
        var lines = text.lines().limit(MAX_LINES + 1L).toList();
        if (lines.size() > MAX_LINES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "最多导入 100 行");
        }

        var valid = new ArrayList<SecurityEvent>();
        var errors = new ArrayList<LineError>();
        int total = 0;
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            if (line.isBlank()) {
                continue;
            }
            total++;
            try {
                valid.add(parser.apply(line));
            } catch (IllegalArgumentException exception) {
                errors.add(new LineError(index + 1, exception.getMessage()));
            }
        }
        if (total == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入日志文本");
        }
        return new ParsedBatch(total, valid, errors);
    }

    private static ZoneId parseZone(String zone) {
        try {
            return zone == null ? null : ZoneId.of(zone);
        } catch (DateTimeException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "时区无效");
        }
    }

    private static String readText(HttpServletRequest request) throws IOException {
        byte[] bytes = request.getInputStream().readNBytes(MAX_BYTES + 1);
        if (bytes.length > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "日志正文最多 64 KiB");
        }
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "日志必须是 UTF-8");
        }
    }

    private record ParsedBatch(int total, List<SecurityEvent> events, List<LineError> errors) { }
    record HttpPreview(OffsetDateTime eventTime, String sourceIp, SecurityEvent.HttpRequest http) { }
    record LineError(int line, String reason) { }
    record TextReceipt(@com.fasterxml.jackson.annotation.JsonUnwrapped Receipt receipt,
                       List<LineError> errors, List<HttpPreview> preview) { }
}
