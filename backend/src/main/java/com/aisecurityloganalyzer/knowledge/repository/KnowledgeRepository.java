package com.aisecurityloganalyzer.knowledge.repository;

import com.aisecurityloganalyzer.common.SqlLoader;
import com.aisecurityloganalyzer.knowledge.chunking.TextChunker;
import com.aisecurityloganalyzer.knowledge.model.Knowledge.*;
import com.aisecurityloganalyzer.knowledge.parsing.DocumentParser.ParsedDocument;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.SqlArrayValue;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class KnowledgeRepository {
    private static final RowMapper<Document> DOCUMENT = (row, index) -> new Document(
            row.getObject("id", UUID.class), row.getString("title"), row.getString("source"), row.getString("license"),
            Visibility.valueOf(row.getString("visibility")), Status.valueOf(row.getString("status")),
            row.getObject("created_at", OffsetDateTime.class), row.getObject("updated_at", OffsetDateTime.class));

    private static final RowMapper<Version> VERSION = (row, index) -> new Version(
            row.getObject("id", UUID.class), row.getInt("version_number"), ContentType.valueOf(row.getString("content_type")),
            row.getInt("character_count"), row.getInt("chunk_count"), row.getObject("created_at", OffsetDateTime.class));

    private final JdbcClient jdbc;
    private final String insertDocument;
    private final String lockDocument;
    private final String listDocuments;
    private final String findDocument;
    private final String touchDocument;
    private final String changeStatus;
    private final String insertVersion;
    private final String findVersionByHash;
    private final String findVersion;
    private final String listVersions;
    private final String hasVersion;
    private final String insertChunk;
    private final String listChunks;

    KnowledgeRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        insertDocument = sql.load("knowledge/insert-document.sql");
        lockDocument = sql.load("knowledge/lock-document.sql");
        listDocuments = sql.load("knowledge/list-documents.sql");
        findDocument = sql.load("knowledge/find-document.sql");
        touchDocument = sql.load("knowledge/touch-document.sql");
        changeStatus = sql.load("knowledge/change-status.sql");
        insertVersion = sql.load("knowledge/insert-version.sql");
        findVersionByHash = sql.load("knowledge/find-version-by-hash.sql");
        findVersion = sql.load("knowledge/find-version.sql");
        listVersions = sql.load("knowledge/list-versions.sql");
        hasVersion = sql.load("knowledge/has-version.sql");
        insertChunk = sql.load("knowledge/insert-chunk.sql");
        listChunks = sql.load("knowledge/list-chunks.sql");
    }

    public UUID create(Metadata metadata, UUID actor) {
        return jdbc.sql(insertDocument).param("title", metadata.title()).param("source", metadata.source())
                .param("license", metadata.license()).param("visibility", metadata.visibility().name())
                .param("actor", actor).query(UUID.class).single();
    }

    public Optional<Status> lock(UUID id) {
        return jdbc.sql(lockDocument).param("id", id).query(String.class).optional().map(Status::valueOf);
    }

    public Optional<Document> find(UUID id, boolean admin) {
        return jdbc.sql(findDocument).param("id", id).param("admin", admin).query(DOCUMENT).optional();
    }

    public List<Document> list(boolean admin, int limit, long offset) {
        return jdbc.sql(listDocuments).param("admin", admin).param("limit", limit).param("offset", offset)
                .query(DOCUMENT).list();
    }

    public void touch(UUID id) {
        jdbc.sql(touchDocument).param("id", id).update();
    }

    public void changeStatus(UUID id, Status status) {
        jdbc.sql(changeStatus).param("id", id).param("status", status.name()).update();
    }

    public Optional<Version> findByHash(UUID documentId, String hash) {
        return jdbc.sql(findVersionByHash).param("documentId", documentId).param("hash", hash)
                .query(VERSION).optional();
    }

    public Version insertVersion(UUID documentId, ParsedDocument parsed, int chunkCount, UUID actor) {
        return jdbc.sql(insertVersion).param("documentId", documentId).param("content", parsed.content())
                .param("hash", parsed.contentHash()).param("type", parsed.contentType().name())
                .param("chunkCount", chunkCount).param("actor", actor).query(VERSION).single();
    }

    public Optional<VersionDetail> findVersion(UUID documentId, UUID versionId) {
        return jdbc.sql(findVersion).param("documentId", documentId).param("versionId", versionId)
                .query((row, index) -> new VersionDetail(VERSION.mapRow(row, index), row.getString("content"),
                        row.getString("content_hash"))).optional();
    }

    public boolean hasVersion(UUID documentId, UUID versionId) {
        return jdbc.sql(hasVersion).param("documentId", documentId).param("versionId", versionId)
                .query(Boolean.class).single();
    }

    public List<Version> listVersions(UUID documentId, int limit, long offset) {
        return jdbc.sql(listVersions).param("documentId", documentId).param("limit", limit).param("offset", offset)
                .query(VERSION).list();
    }

    public void insertChunk(UUID versionId, int index, TextChunker.Segment chunk, String strategy, int strategyVersion) {
        jdbc.sql(insertChunk).param("versionId", versionId).param("index", index).param("content", chunk.content())
                .param("headingPath", new SqlArrayValue("text", chunk.headingPath().toArray()))
                .param("start", chunk.sourceStart()).param("end", chunk.sourceEnd())
                .param("count", chunk.characterCount()).param("strategy", strategy)
                .param("strategyVersion", strategyVersion).update();
    }

    public List<Chunk> listChunks(UUID versionId, int limit, long offset) {
        return jdbc.sql(listChunks).param("versionId", versionId).param("limit", limit).param("offset", offset)
                .query((row, index) -> new Chunk(row.getObject("id", UUID.class), row.getInt("chunk_index"),
                        row.getString("content"), List.of((String[]) row.getArray("heading_path").getArray()),
                        row.getInt("source_start"), row.getInt("source_end"), row.getInt("character_count"),
                        row.getString("chunking_strategy"), row.getInt("strategy_version")))
                .list();
    }
}
