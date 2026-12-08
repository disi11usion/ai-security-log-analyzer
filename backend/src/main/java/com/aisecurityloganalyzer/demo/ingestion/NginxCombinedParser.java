package com.aisecurityloganalyzer.demo.ingestion;

import com.aisecurityloganalyzer.common.IpLiteral;
import com.aisecurityloganalyzer.log.model.SecurityEvent;

import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class NginxCombinedParser {

    private static final Pattern LINE = Pattern.compile(
            "(?<ip>\\S+) - \\S+ \\[(?<timestamp>[^\\]]{1,48})] \""
            + "(?<method>[A-Z][A-Z0-9_-]{0,31}) (?<target>[^\"\\s]+) HTTP/[0-9](?:\\.[0-9])?\""
            + " (?<status>[0-9]{3}) (?:[0-9]+|-) \"[^\"]*+\" \"[^\"]*+\"");
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter
            .ofPattern("dd/MMM/uuuu:HH:mm:ss xx", Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
    // Longest prefixes first. Only these fixed route names can reach storage.
    private static final List<String> PUBLIC_ROUTES = List.of(
            "/api/v1/users", "/api/v1/orders", "/api/v1", "/api", "/health", "/login", "/logout", "/assets", "/search");

    private NginxCombinedParser() { }

    public static SecurityEvent parse(String line) {
        if (line.length() > 4096) {
            throw new IllegalArgumentException("Nginx 日志行超过 4096 个字符");
        }
        var fields = LINE.matcher(line);
        if (!fields.matches()) {
            throw new IllegalArgumentException("不支持的 Nginx Combined 日志格式");
        }

        String ip = fields.group("ip");
        if (!IpLiteral.isValid(ip)) {
            throw new IllegalArgumentException("源 IP 无效");
        }

        int status = Integer.parseInt(fields.group("status"));
        if (status < 100 || status > 599) {
            throw new IllegalArgumentException("HTTP 状态码必须在 100–599 之间");
        }

        String method = fields.group("method");
        String path = redactPath(method, fields.group("target"));
        return new SecurityEvent(null, parseTimestamp(fields.group("timestamp")), ip, SecurityEvent.Type.HTTP_REQUEST,
                new SecurityEvent.HttpRequest(method, path, status));
    }

    private static OffsetDateTime parseTimestamp(String value) {
        try {
            OffsetDateTime time = OffsetDateTime.parse(value, TIMESTAMP).withOffsetSameInstant(ZoneOffset.UTC);
            if (time.getYear() >= 1 && time.getYear() <= 9999) {
                return time;
            }
        } catch (DateTimeException ignored) {
            // Report a fixed message because the input can contain arbitrary text.
        }
        throw new IllegalArgumentException("Nginx 时间戳或 UTC 偏移无效");
    }

    private static String redactPath(String method, String target) {
        if ("OPTIONS".equals(method) && "*".equals(target)) {
            return "*";
        }
        if (!target.startsWith("/") || target.startsWith("//")) {
            throw new IllegalArgumentException("请求目标必须是站内路径或 OPTIONS *");
        }
        // Drop the full query and fragment. Do not decode escapes or reflect user-controlled path segments.
        String path = target.split("[?#]", 2)[0];
        if ("/".equals(path)) {
            return "/";
        }
        for (String route : PUBLIC_ROUTES) {
            if (path.equals(route)) {
                return route;
            }
            if (path.startsWith(route + "/")) {
                return route + "/:redacted";
            }
        }
        return "/:redacted";
    }
}
