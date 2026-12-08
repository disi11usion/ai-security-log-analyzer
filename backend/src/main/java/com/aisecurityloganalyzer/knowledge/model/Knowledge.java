package com.aisecurityloganalyzer.knowledge.model;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class Knowledge {

    private Knowledge() { }

    public enum Visibility { SHARED, RESTRICTED }
    public enum Status { CHUNKED, WITHDRAWN, DELETED }
    public enum ContentType { MARKDOWN, TEXT }

    public record Metadata(String title, String source, String license, Visibility visibility) { }

    public record Document(UUID id, String title, String source, String license, Visibility visibility, Status status,
                           OffsetDateTime createdAt, OffsetDateTime updatedAt) { }

    public record Version(UUID id, int versionNumber, ContentType contentType, int characterCount, int chunkCount,
                          OffsetDateTime createdAt) { }

    public record VersionDetail(Version version, String content, String contentHash) { }

    public record UploadResult(UUID documentId, Version version, boolean duplicate) { }

    public record Chunk(UUID id, int chunkIndex, String content, List<String> headingPath, int sourceStart,
                        int sourceEnd, int characterCount, String chunkingStrategy, int strategyVersion) { }

    public record Page<T>(List<T> items, int page, int size, boolean hasNext) {
        public static <T> Page<T> from(List<T> rows, int page, int size) {
            boolean hasNext = rows.size() > size;
            return new Page<>(hasNext ? rows.subList(0, size) : rows, page, size, hasNext);
        }
    }
}
