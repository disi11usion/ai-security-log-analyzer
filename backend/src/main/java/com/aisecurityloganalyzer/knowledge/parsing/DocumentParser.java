package com.aisecurityloganalyzer.knowledge.parsing;

import com.aisecurityloganalyzer.knowledge.model.Knowledge.ContentType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

@Component
public class DocumentParser {

    static final int MAX_BYTES = 256 * 1024;
    static final int MAX_CHARACTERS = 100_000;

    public ParsedDocument parse(String filename, String mediaType, InputStream input) throws IOException {
        ContentType type = parseType(filename, mediaType);
        byte[] bytes = input.readNBytes(MAX_BYTES + 1);
        if (bytes.length > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "文档大小最多 256 KiB");
        }

        String content;
        try {
            content = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "文件必须使用有效 UTF-8");
        }
        if (content.startsWith("\uFEFF")) {
            content = content.substring(1);
        }
        content = content.replace("\r\n", "\n").replace('\r', '\n');
        if (content.isBlank() || content.indexOf('\0') >= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "文档为空或包含 NUL 字符");
        }
        if (content.codePointCount(0, content.length()) > MAX_CHARACTERS) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "文档最多 100000 个 Unicode 码点");
        }
        return new ParsedDocument(type, content, sha256(content));
    }

    private static ContentType parseType(String filename, String mediaType) {
        if (filename == null || filename.isBlank() || filename.length() > 255 || filename.indexOf('/') >= 0
                || filename.indexOf('\\') >= 0 || filename.codePoints().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "文件名无效");
        }
        String lower = filename.toLowerCase(Locale.ROOT);
        String mime = mediaType == null ? "" : mediaType.split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
        boolean text = mime.isEmpty() || mime.equals("application/octet-stream") || mime.equals("text/plain");
        if (lower.endsWith(".md") && (text || mime.equals("text/markdown"))) {
            return ContentType.MARKDOWN;
        }
        if (lower.endsWith(".txt") && text) {
            return ContentType.TEXT;
        }
        throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "仅支持 Markdown (.md) 或文本 (.txt)");
    }

    private static String sha256(String content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    public record ParsedDocument(ContentType contentType, String content, String contentHash) { }
}
