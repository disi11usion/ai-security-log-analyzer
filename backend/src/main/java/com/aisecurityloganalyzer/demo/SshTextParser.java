package com.aisecurityloganalyzer.demo;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class SshTextParser {

    private static final Pattern LINE = Pattern.compile(
            "^(?:(?<iso>[0-9]{4}-\\S+)|(?<month>[A-Za-z]{3}) +(?<day>[0-9]{1,2}) (?<clock>\\d{2}:\\d{2}:\\d{2}))"
            + " +\\S+ +sshd(?:\\[\\d+])?: +(?<result>Failed|Accepted) (?:password|publickey)"
            + " for (?:(?<invalid>invalid user) )?\\S+ from (?<ip>[0-9A-Fa-f:.]{2,45}) port (?<port>[0-9]{1,5})(?: +ssh2(?: +.*)?)?$");
    private static final Pattern IPV4 = Pattern.compile("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}");
    private static final DateTimeFormatter SYSLOG_TIME = DateTimeFormatter
            .ofPattern("MMM d HH:mm:ss uuuu", Locale.ENGLISH)
            .withResolverStyle(ResolverStyle.STRICT);

    private SshTextParser() {
    }

    static SshEvent parse(String line, Integer year, ZoneId zone) {
        if (line.length() > 1024) {
            throw new IllegalArgumentException("日志行超过 1024 个字符");
        }
        Matcher fields = LINE.matcher(line);
        if (!fields.matches()) {
            throw new IllegalArgumentException("不支持的 SSH 认证日志格式");
        }

        boolean failed = "Failed".equals(fields.group("result"));
        if (!failed && fields.group("invalid") != null) {
            throw new IllegalArgumentException("认证结果与用户名状态冲突");
        }

        String sourceIp = fields.group("ip");
        if (!isHostAddress(sourceIp)) {
            throw new IllegalArgumentException("源 IP 无效");
        }
        int sourcePort = Integer.parseInt(fields.group("port"));
        if (sourcePort < 1 || sourcePort > 65535) {
            throw new IllegalArgumentException("源端口无效");
        }

        OffsetDateTime eventTime = parseTime(fields, year, zone);
        return new SshEvent(null, eventTime.withOffsetSameInstant(ZoneOffset.UTC), sourceIp,
                failed ? SshEvent.Type.AUTH_FAILURE : SshEvent.Type.AUTH_SUCCESS);
    }

    private static OffsetDateTime parseTime(Matcher fields, Integer year, ZoneId zone) {
        try {
            if (fields.group("iso") != null) {
                return OffsetDateTime.parse(fields.group("iso"));
            }
            if (year == null || zone == null) {
                throw new IllegalArgumentException("传统 syslog 时间需要导入年份和时区");
            }
            var local = LocalDateTime.parse(
                    fields.group("month") + " " + Integer.parseInt(fields.group("day"))
                    + " " + fields.group("clock") + " " + year, SYSLOG_TIME);
            var offsets = zone.getRules().getValidOffsets(local);
            if (offsets.size() != 1) {
                throw new IllegalArgumentException("本地时间不存在或有歧义，请使用带 UTC 偏移的时间戳");
            }
            return local.atOffset(offsets.getFirst());
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("时间戳无效，ISO 时间必须含 UTC 偏移");
        }
    }

    private static boolean isHostAddress(String address) {
        if (address.indexOf(':') >= 0) {
            try {
                new URI("http://[" + address + "]/");
                return true;
            } catch (URISyntaxException exception) {
                return false;
            }
        }
        if (!IPV4.matcher(address).matches()) {
            return false;
        }
        for (String part : address.split("\\.")) {
            if (Integer.parseInt(part) > 255 || (part.length() > 1 && part.startsWith("0"))) {
                return false;
            }
        }
        return true;
    }
}
