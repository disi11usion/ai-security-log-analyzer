package com.aisecurityloganalyzer.model;

import java.util.regex.Pattern;
import java.util.stream.Collectors;

public final class FixturePrivacy {
    private FixturePrivacy() {}

    // Conservative screening. Cloud excerpts also require a reviewed corpus hash and current publication.
    private static final Pattern PRIVATE = Pattern.compile(
            "(?iu)password|passwd|secret|token|bearer|authorization|api[ _-]?key|密码|密钥|@|"
                    + "(?:[0-9]{1,3}\\.){3}[0-9]{1,3}|[a-f0-9]{0,4}:[a-f0-9]{0,4}:|https?://");

    public static boolean sensitive(String text) {
        return PRIVATE.matcher(text).find();
    }

    public static String redact(String text) {
        return text.lines().map(line -> sensitive(line) ? "[REDACTED]" : line)
                .collect(Collectors.joining("\n"));
    }
}
