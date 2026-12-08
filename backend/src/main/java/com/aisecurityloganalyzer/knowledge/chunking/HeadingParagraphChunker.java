package com.aisecurityloganalyzer.knowledge.chunking;

import com.aisecurityloganalyzer.knowledge.model.Knowledge.ContentType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

@Component
public class HeadingParagraphChunker implements TextChunker {

    private static final int MAX_CHUNKS = 512;
    private static final Pattern ATX = Pattern.compile(" {0,3}(#{1,6})(?:[ \\t]+(.*)|[ \\t]*)");
    private static final Pattern FENCE = Pattern.compile(" {0,3}(\u0060{3,}|~{3,})(.*)");
    private static final Pattern SETEXT = Pattern.compile(" {0,3}(=+|-+)[ \\t]*");
    private static final Pattern BLOCK_MARKER = Pattern.compile(
            "^ {0,3}(?:>[ \\t]?|(?:[-+*]|[0-9]+[.)])[ \\t]+|#{1,6}(?:[ \\t]|$)).*");

    private final int size;
    private final int overlap;

    public HeadingParagraphChunker(@Value("${knowledge.chunking.size:800}") int size,
                                   @Value("${knowledge.chunking.overlap:100}") int overlap) {
        if (size < 1 || size > 4096 || overlap < 0 || overlap >= size) {
            throw new IllegalArgumentException("Chunk size must be 1–4096 and overlap must be smaller");
        }
        this.size = size;
        this.overlap = overlap;
    }

    @Override
    public String strategy() {
        return "HEADING_PARAGRAPH";
    }

    @Override
    public int strategyVersion() {
        return 1;
    }

    @Override
    public List<Segment> split(String text, ContentType type) {
        int[] codePoints = text.codePoints().toArray();
        BitSet paragraphs = new BitSet(codePoints.length + 1);
        var sections = sections(text, type, paragraphs);
        var result = new ArrayList<Segment>();
        for (Section section : sections) {
            splitSection(codePoints, paragraphs, section, result);
        }
        return List.copyOf(result);
    }

    private static List<Section> sections(String text, ContentType type, BitSet paragraphs) {
        var sections = new ArrayList<Section>();
        String[] titles = new String[6];
        List<String> path = List.of();
        int start = 0;
        int offset = 0;
        String fence = "";
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            int next = offset + line.codePointCount(0, line.length()) + (i + 1 < lines.length ? 1 : 0);
            if (type == ContentType.MARKDOWN) {
                var marker = FENCE.matcher(line);
                if (!fence.isEmpty()) {
                    if (marker.matches() && marker.group(1).startsWith(fence) && marker.group(2).isBlank()) {
                        fence = "";
                    }
                    offset = next;
                    continue;
                }
                if (marker.matches()) {
                    fence = marker.group(1);
                    offset = next;
                    continue;
                }
                Heading heading = heading(lines, i);
                if (heading != null) {
                    if (offset > start) {
                        sections.add(new Section(start, offset, path));
                    }
                    Arrays.fill(titles, heading.level() - 1, titles.length, null);
                    titles[heading.level() - 1] = heading.title();
                    path = Arrays.stream(titles).filter(Objects::nonNull).filter(title -> !title.isEmpty()).toList();
                    start = offset;
                }
            }
            if (line.isBlank()) {
                paragraphs.set(next);
            }
            offset = next;
        }
        sections.add(new Section(start, offset, path));
        return sections;
    }

    private static Heading heading(String[] lines, int index) {
        String line = lines[index];
        var atx = ATX.matcher(line);
        if (atx.matches()) {
            String title = Objects.toString(atx.group(2), "").replaceFirst("(?:^|[ \\t])#+[ \\t]*$", "").strip();
            return new Heading(atx.group(1).length(), label(title));
        }
        if (index + 1 < lines.length && !line.isBlank() && !line.startsWith("    ") && !line.startsWith("\t")
                && !BLOCK_MARKER.matcher(line).matches() && !SETEXT.matcher(line).matches()) {
            var underline = SETEXT.matcher(lines[index + 1]);
            if (underline.matches()) {
                return new Heading(underline.group(1).startsWith("=") ? 1 : 2, label(line.strip()));
            }
        }
        return null;
    }

    private static String label(String title) {
        int count = title.codePointCount(0, title.length());
        return title.substring(0, title.offsetByCodePoints(0, Math.min(count, 160)));
    }

    private void splitSection(int[] points, BitSet paragraphs, Section section, List<Segment> result) {
        int start = section.start();
        int lastEnd = start;
        while (start < section.end()) {
            int limit = Math.min(start + size, section.end());
            int earliest = Math.max(lastEnd + 1, start + overlap + 1);
            int end = limit == section.end() ? limit : boundary(points, paragraphs, earliest, limit);
            String content = new String(points, start, end - start);
            if (!content.isBlank()) {
                if (result.size() >= MAX_CHUNKS) {
                    throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "文档分块最多 512 个");
                }
                result.add(new Segment(content, section.path(), start, end));
            }
            if (end == section.end()) {
                break;
            }
            lastEnd = end;
            start = Math.max(start + 1, end - overlap);
        }
    }

    private static int boundary(int[] points, BitSet paragraphs, int earliest, int limit) {
        int paragraphEnd = paragraphs.previousSetBit(limit);
        if (paragraphEnd >= earliest) {
            return paragraphEnd;
        }
        for (int end = limit; end >= earliest; end--) {
            int previous = points[end - 1];
            if ("。！？".indexOf(previous) >= 0 || (".!?".indexOf(previous) >= 0 && Character.isWhitespace(points[end]))) {
                return end;
            }
        }
        for (int end = limit; end >= earliest; end--) {
            if (Character.isWhitespace(points[end - 1])) {
                return end;
            }
        }
        return limit;
    }

    private record Heading(int level, String title) { }
    private record Section(int start, int end, List<String> path) { }
}
