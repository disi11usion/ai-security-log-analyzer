package com.aisecurityloganalyzer.knowledge.application;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Component
class SecurityTerminology {
    private static final Pattern TERM = Pattern.compile("[a-z0-9]{2,40}");
    private static final Set<String> QUESTION_WORDS = Set.of("what", "which", "why", "how", "when", "where", "who", "can",
            "could", "should", "would", "does", "before", "after", "about", "following", "this", "there", "they", "with", "or", "not",
            "from", "that", "them", "the", "and", "for", "into", "are", "was", "have", "you", "any", "i", "me",
            "verify", "first", "exact", "include", "look", "make", "show", "tell", "give", "check", "information");
    private final List<Entry> entries;

    SecurityTerminology() throws IOException {
        var loaded = new ArrayList<Entry>();
        try (var stream = new ClassPathResource("knowledge/security-terms-v1.tsv").getInputStream();
             var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                if (!line.isBlank() && !line.startsWith("#")) {
                    var columns = line.split("\t", -1);
                    String phrase = columns[0];
                    Pattern pattern = phrase.matches("[a-z ]+")
                            ? Pattern.compile("(?<![a-z0-9])" + Pattern.quote(phrase) + "(?![a-z0-9])")
                            : Pattern.compile(Pattern.quote(phrase));
                    loaded.add(new Entry(pattern, columns[1], phrase.length()));
                }
            }
        }
        entries = loaded.stream().sorted(Comparator.comparingInt(Entry::length).reversed()).toList();
    }

    Query normalize(String raw, boolean enhance) {
        String input = Normalizer.normalize(raw, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        var terms = new LinkedHashSet<String>();
        if (enhance) {
            String remaining = input;
            for (Entry entry : entries) {
                var match = entry.pattern().matcher(remaining);
                if (match.find()) {
                    append(terms, entry.expansion());
                    // Consume matched phrases, so a longer specific term is not expanded again as generic words.
                    remaining = match.replaceAll(" ");
                }
            }
        }
        append(terms, input);
        List<String> bounded = terms.stream().limit(24).toList();
        String lexical = String.join(" ", bounded);
        // Retain the original query when there is no vetted English projection.
        return new Query(enhance && !lexical.isEmpty() ? lexical : raw.strip(), lexical, String.join(" OR ", bounded));
    }

    private static void append(Set<String> terms, String input) {
        var tokens = TERM.matcher(input);
        while (tokens.find()) {
            String term = tokens.group();
            if (!QUESTION_WORDS.contains(term)) {
                terms.add(term);
            }
        }
    }

    record Query(String vector, String terms, String disjunction) { }
    private record Entry(Pattern pattern, String expansion, int length) { }
}
