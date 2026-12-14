package com.aisecurityloganalyzer.knowledge.repository;

import com.aisecurityloganalyzer.common.SqlLoader;
import com.aisecurityloganalyzer.knowledge.model.Retrieval.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class VectorIndexRepository {
    private final JdbcClient jdbc;
    private final SqlLoader sql;

    VectorIndexRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.sql = sql;
    }

    private JdbcClient.StatementSpec statement(String name) {
        return jdbc.sql(sql.load("knowledge-index/" + name + ".sql"));
    }

    public List<Space> spaces() {
        return statement("spaces").query((row, index) -> mapSpace(row, "id", row.getBoolean("active"))).list();
    }

    public Optional<Space> activeSpace() {
        return statement("active-space").query((row, index) -> mapSpace(row, "id", true)).optional();
    }

    private static Space mapSpace(ResultSet row, String id, boolean active) throws SQLException {
        return new Space(row.getObject(id, UUID.class), row.getString("provider"), row.getString("model"),
                row.getString("model_revision"), row.getInt("dimensions"), row.getString("preprocessor"), active);
    }

    public void lockCatalog() {
        statement("lock-catalog").query(Boolean.class).single();
    }

    public boolean activate(UUID id) {
        return statement("activate").param("space", id).update() == 1;
    }

    public boolean ownsVersion(UUID document, UUID version) {
        return jdbc.sql(sql.load("knowledge/has-version.sql")).param("documentId", document)
                .param("versionId", version).query(Boolean.class).single();
    }

    public Optional<EligibleVersion> eligible(UUID document, UUID version) {
        return statement("eligible-version").param("document", document).param("version", version)
                .query((row, index) -> new EligibleVersion(row.getLong("publication_revision"), row.getString("content_hash")))
                .optional();
    }

    public UUID enqueue(UUID document, UUID version, EligibleVersion candidate, Space space, String source,
                        Category category, UUID actor) {
        return statement("enqueue").param("document", document).param("version", version)
                .param("space", space.id()).param("dimensions", space.dimensions()).param("revision", candidate.revision())
                .param("source", source).param("category", category.name()).param("actor", actor).query(UUID.class).single();
    }

    public Optional<Job> job(UUID id) {
        return statement("job").param("id", id).query((row, index) -> new Job(
                row.getObject("id", UUID.class), row.getObject("document_id", UUID.class),
                row.getObject("version_id", UUID.class), row.getObject("space_id", UUID.class),
                JobStatus.valueOf(row.getString("status")), row.getInt("attempts"), row.getString("failure_code"),
                row.getInt("chunk_count"), row.getInt("processed"), row.getObject("updated_at", OffsetDateTime.class)))
                .optional();
    }

    public Optional<Claimed> claim() {
        statement("expire").update();
        return statement("claim").query((row, index) -> new Claimed(row.getObject("id", UUID.class),
                row.getObject("document_id", UUID.class), row.getObject("version_id", UUID.class),
                row.getObject("lease_id", UUID.class), row.getLong("publication_revision"),
                mapSpace(row, "space_id", false), row.getLong("wait_ms"), row.getInt("attempts"))).optional();
    }

    public List<ChunkInput> pendingChunks(Claimed job, int size) {
        return statement("chunks").param("id", job.id()).param("version", job.versionId()).param("limit", size)
                .query((row, index) -> new ChunkInput(row.getObject("id", UUID.class), row.getString("content"))).list();
    }

    public boolean renew(Claimed job) {
        return lease("renew", job).update() == 1;
    }

    public void insert(Claimed job, UUID chunk, String hash, float[] vector) {
        statement("insert-vector").param("id", job.id()).param("version", job.versionId())
                .param("dimensions", job.space().dimensions()).param("chunk", chunk).param("hash", hash)
                .param("embedding", Arrays.toString(vector)).update();
    }

    public boolean ready(Claimed job) {
        return lease("ready", job).update() == 1;
    }

    public void publish(Claimed job) {
        statement("publish").param("id", job.id()).param("document", job.documentId())
                .param("space", job.space().id()).update();
    }

    public boolean fail(Claimed job, String reason, boolean retry) {
        return lease("fail", job).param("retry", retry).param("reason", reason).update() == 1;
    }

    private JdbcClient.StatementSpec lease(String query, Claimed job) {
        return statement(query).param("id", job.id()).param("lease", job.leaseId());
    }

    public boolean hasVisibleIndex(UUID space, boolean admin) {
        return statement("has-visible-index").param("space", space).param("admin", admin)
                .query(Boolean.class).single();
    }

    public List<Hit> search(UUID space, boolean admin, Category category, int limit, float[] vector) {
        return statement("search").param("space", space).param("admin", admin).param("limit", limit)
                .param("category", category == null ? "" : category.name()).param("embedding", Arrays.toString(vector))
                .query((row, index) -> mapHit(row)).list();
    }

    public List<LexicalHit> searchLexical(UUID space, boolean admin, Category category, int limit,
                                          String terms, String disjunction) {
        return statement("search-lexical").param("space", space).param("admin", admin).param("limit", limit)
                .param("category", category == null ? "" : category.name()).param("terms", terms)
                .param("disjunction", disjunction).query((row, index) ->
                        new LexicalHit(mapHit(row), row.getInt("matched_terms"))).list();
    }

    private static Hit mapHit(ResultSet row) throws SQLException {
        return new Hit(row.getString("source_id"), Category.valueOf(row.getString("category")),
                row.getObject("document_id", UUID.class), row.getObject("version_id", UUID.class),
                row.getInt("version_number"), row.getObject("chunk_id", UUID.class), row.getObject("index_id", UUID.class),
                row.getLong("publication_revision"), row.getString("title"), row.getString("source"), row.getString("license"),
                List.of((String[]) row.getArray("heading_path").getArray()), row.getString("content"),
                row.getInt("source_start"), row.getInt("source_end"), row.getObject("distance", Double.class), null);
    }

    public record EligibleVersion(long revision, String contentHash) { }
    public record Claimed(UUID id, UUID documentId, UUID versionId, UUID leaseId, long revision, Space space, long waitMs, int attempts) { }
    public record ChunkInput(UUID id, String text) { }
}
