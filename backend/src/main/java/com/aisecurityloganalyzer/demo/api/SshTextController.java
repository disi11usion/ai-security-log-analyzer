package com.aisecurityloganalyzer.demo.api;

import com.aisecurityloganalyzer.demo.application.SshDemoService;
import com.aisecurityloganalyzer.demo.ingestion.SshTextParser;
import com.aisecurityloganalyzer.demo.model.SshEvent;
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
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/demo/sources")
class SshTextController {

    private static final int MAX_BYTES = 64 * 1024;
    private static final int MAX_LINES = 100;

    private final SshDemoService service;

    SshTextController(SshDemoService service) {
        this.service = service;
    }

    @PostMapping(path = "/{sourceKey}/ssh-text", consumes = MediaType.TEXT_PLAIN_VALUE)
    TextImportResult importText(
            @PathVariable @Pattern(regexp = "[a-z0-9][a-z0-9_-]{0,79}") String sourceKey,
            @RequestParam(required = false) @Min(1970) @Max(9999) Integer year,
            @RequestParam(required = false) @Size(max = 64) String zone,
            HttpServletRequest request
    ) throws IOException {
        ZoneId sourceZone = parseZone(zone);
        var lines = readText(request).lines().limit(MAX_LINES + 1L).toList();
        if (lines.size() > MAX_LINES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "最多导入 100 行");
        }

        var valid = new ArrayList<SshEvent>();
        var errors = new ArrayList<LineError>();
        int total = 0;
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            if (line.isBlank()) {
                continue;
            }
            total++;
            try {
                valid.add(SshTextParser.parse(line, year, sourceZone));
            } catch (IllegalArgumentException exception) {
                errors.add(new LineError(index + 1, exception.getMessage()));
            }
        }
        if (total == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入 SSH 认证日志");
        }

        var result = service.importEvents(sourceKey, valid);
        return new TextImportResult(total, result.accepted(), errors.size(), result.alertsUpdated(), errors);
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

    record LineError(int line, String reason) { }
    record TextImportResult(int total, int accepted, int rejected, int alertsUpdated, List<LineError> errors) { }
}
