package com.aisecurityloganalyzer.knowledge.application;

import com.aisecurityloganalyzer.knowledge.chunking.TextChunker;
import com.aisecurityloganalyzer.knowledge.model.Knowledge.*;
import com.aisecurityloganalyzer.knowledge.parsing.DocumentParser.ParsedDocument;
import com.aisecurityloganalyzer.knowledge.repository.KnowledgeRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
public class KnowledgeService {
    private final KnowledgeRepository repository;
    private final TextChunker chunker;

    KnowledgeService(KnowledgeRepository repository, TextChunker chunker) {
        this.repository = repository;
        this.chunker = chunker;
    }

    @Transactional
    public UploadResult create(Metadata metadata, ParsedDocument parsed, UUID actor) {
        return persistVersion(repository.create(metadata, actor), parsed, actor);
    }

    @Transactional
    public UploadResult addVersion(UUID id, ParsedDocument parsed, UUID actor) {
        Status status = repository.lock(id).orElseThrow(KnowledgeService::notFound);
        if (status != Status.CHUNKED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "已撤回或删除的文档不能上传新版本");
        }
        return repository.findByHash(id, parsed.contentHash())
                .map(version -> new UploadResult(id, version, true))
                .orElseGet(() -> {
                    UploadResult result = persistVersion(id, parsed, actor);
                    repository.touch(id);
                    return result;
                });
    }

    private UploadResult persistVersion(UUID id, ParsedDocument parsed, UUID actor) {
        var chunks = chunker.split(parsed.content(), parsed.contentType());
        Version version = repository.insertVersion(id, parsed, chunks.size(), actor);
        int index = 0;
        for (TextChunker.Segment chunk : chunks) {
            repository.insertChunk(version.id(), index++, chunk, chunker.strategy(), chunker.strategyVersion());
        }
        return new UploadResult(id, version, false);
    }

    public Page<Document> documents(boolean admin, int page, int size) {
        return Page.from(repository.list(admin, size + 1, (long) page * size), page, size);
    }

    public Document document(UUID id, boolean admin) {
        return repository.find(id, admin).orElseThrow(KnowledgeService::notFound);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page<Version> versions(UUID id, boolean admin, int page, int size) {
        document(id, admin);
        return Page.from(repository.listVersions(id, size + 1, (long) page * size), page, size);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public VersionDetail version(UUID id, UUID versionId, boolean admin) {
        document(id, admin);
        return repository.findVersion(id, versionId).orElseThrow(KnowledgeService::notFound);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page<Chunk> chunks(UUID id, UUID versionId, boolean admin, int page, int size) {
        document(id, admin);
        if (!repository.hasVersion(id, versionId)) {
            throw notFound();
        }
        return Page.from(repository.listChunks(versionId, size + 1, (long) page * size), page, size);
    }

    @Transactional
    public void withdraw(UUID id) {
        if (repository.lock(id).orElseThrow(KnowledgeService::notFound) == Status.DELETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "文档已删除");
        }
        repository.changeStatus(id, Status.WITHDRAWN);
    }

    @Transactional
    public void delete(UUID id) {
        repository.lock(id).orElseThrow(KnowledgeService::notFound);
        repository.changeStatus(id, Status.DELETED);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到知识文档或版本");
    }
}
