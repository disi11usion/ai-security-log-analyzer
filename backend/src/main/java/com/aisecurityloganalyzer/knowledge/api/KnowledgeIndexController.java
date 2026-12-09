package com.aisecurityloganalyzer.knowledge.api;

import com.aisecurityloganalyzer.auth.application.AccountPrincipal;
import com.aisecurityloganalyzer.knowledge.application.KnowledgeRetrieval;
import com.aisecurityloganalyzer.knowledge.application.VectorIndexService;
import com.aisecurityloganalyzer.knowledge.model.Retrieval.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/knowledge")
class KnowledgeIndexController {
    private final VectorIndexService indexes;
    private final KnowledgeRetrieval retrieval;

    KnowledgeIndexController(VectorIndexService indexes, KnowledgeRetrieval retrieval) {
        this.indexes = indexes;
        this.retrieval = retrieval;
    }

    @PostMapping("/search")
    Result search(@Valid @RequestBody SearchRequest request, @AuthenticationPrincipal AccountPrincipal account) {
        return retrieval.search(KnowledgeRetrieval.Subject.user(account), Purpose.MANUAL_SEARCH,
                request.query(), request.category(), request.topK() == null ? 5 : request.topK(), request.options());
    }

    @PostMapping("/documents/{documentId}/versions/{versionId}/reindex")
    ResponseEntity<Job> reindex(@PathVariable UUID documentId, @PathVariable UUID versionId,
                                @RequestParam(required = false) UUID spaceId,
                                @AuthenticationPrincipal AccountPrincipal account) {
        Job job = indexes.enqueue(documentId, versionId, spaceId, account.id());
        return ResponseEntity.accepted().location(URI.create("/api/v1/knowledge/index-jobs/" + job.id())).body(job);
    }

    @GetMapping("/index-jobs/{id}")
    Job job(@PathVariable UUID id) {
        return indexes.job(id);
    }

    @GetMapping("/index-spaces")
    List<Space> spaces() {
        return indexes.spaces();
    }

    @PostMapping("/index-spaces/{id}/activate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void activate(@PathVariable UUID id) {
        indexes.activate(id);
    }

    record SearchRequest(@NotBlank @Size(max = 2000) String query, Category category, @Min(1) @Max(10) Integer topK,
                         Mode mode, Boolean enhanced, @Min(0) @Max(2) Integer sourceLimit,
                         @Min(0) @Max(4) Integer minimumTerms, @Min(10) @Max(60) Integer candidateLimit,
                         @Min(1) @Max(100) Integer rrfK) {
        SearchOptions options() {
            return new SearchOptions(mode == null ? Mode.VECTOR : mode, Boolean.TRUE.equals(enhanced),
                    sourceLimit == null ? 0 : sourceLimit, minimumTerms == null ? 0 : minimumTerms,
                    candidateLimit == null ? 20 : candidateLimit, rrfK == null ? 60 : rrfK);
        }
    }
}
