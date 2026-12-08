package com.aisecurityloganalyzer.knowledge.parsing;

import com.aisecurityloganalyzer.knowledge.model.Knowledge.ContentType;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class DocumentParserTest {
    private final DocumentParser parser = new DocumentParser();

    @Test
    void normalizesBomAndNewlinesWithoutChangingStructure() throws IOException {
        var parsed = parse("sample.md", "text/markdown; charset=utf-8", "\uFEFF# 调查 🚦\r\n\r- one  \r");
        assertEquals(ContentType.MARKDOWN, parsed.contentType());
        assertEquals("# 调查 🚦\n\n- one  \n", parsed.content());
        assertEquals(parse("sample.txt", "text/plain", parsed.content()).contentHash(), parsed.contentHash());
        assertEquals(ContentType.TEXT, parse("sample.TXT", null, "plain").contentType());
        assertEquals(64, parsed.contentHash().length());
    }

    @Test
    void rejectsInvalidUtf8EmptyAndNul() {
        expect(HttpStatus.BAD_REQUEST, () -> parser.parse("a.txt", "text/plain",
                new ByteArrayInputStream(new byte[]{(byte) 0xc3, 0x28})));
        expect(HttpStatus.BAD_REQUEST, () -> parse("a.md", null, "\uFEFF \n\t"));
        expect(HttpStatus.BAD_REQUEST, () -> parse("a.txt", null, "odd\0text"));
    }

    @Test
    void rejectsTypesAndPathComponents() {
        expect(HttpStatus.UNSUPPORTED_MEDIA_TYPE, () -> parse("a.html", null, "text"));
        expect(HttpStatus.UNSUPPORTED_MEDIA_TYPE, () -> parse("a.txt", "text/html", "text"));
        expect(HttpStatus.BAD_REQUEST, () -> parse("../a.md", null, "text"));
        expect(HttpStatus.BAD_REQUEST, () -> parse("C:\\path\\a.txt", null, "text"));
    }

    @Test
    void checksByteLimitAndSeparateCodePointLimit() {
        expect(HttpStatus.CONTENT_TOO_LARGE, () -> parse("a.txt", null, "📚".repeat(65_537)));
        expect(HttpStatus.CONTENT_TOO_LARGE, () -> parse("a.txt", null, "a".repeat(100_001)));
        assertDoesNotThrow(() -> parse("a.txt", null, "a".repeat(100_000)));
    }

    private DocumentParser.ParsedDocument parse(String file, String mime, String value) throws IOException {
        return parser.parse(file, mime, new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8)));
    }

    private static void expect(HttpStatus status, org.junit.jupiter.api.function.Executable action) {
        assertEquals(status, assertThrows(ResponseStatusException.class, action).getStatusCode());
    }
}
