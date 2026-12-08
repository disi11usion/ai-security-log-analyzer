package com.aisecurityloganalyzer.knowledge.api;

import com.aisecurityloganalyzer.auth.application.AccountPrincipal;
import com.aisecurityloganalyzer.knowledge.application.KnowledgeService;
import com.aisecurityloganalyzer.knowledge.model.Knowledge.*;
import com.aisecurityloganalyzer.knowledge.parsing.DocumentParser;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping(KnowledgeController.PATH)
class KnowledgeController {
    static final String PATH = "/api/v1/knowledge/documents";
    private final KnowledgeService service;
    private final DocumentParser parser;

    KnowledgeController(KnowledgeService service, DocumentParser parser) {
        this.service = service;
        this.parser = parser;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<UploadResult> create(
            @RequestParam @NotBlank @Size(max = 256) String title,
            @RequestParam @NotBlank @Size(max = 1000) String source,
            @RequestParam @NotBlank @Size(max = 1000) String license,
            @RequestParam(defaultValue = "RESTRICTED") Visibility visibility,
            @RequestParam MultipartFile file,
            @AuthenticationPrincipal AccountPrincipal account) throws IOException {
        if (title.indexOf('\0') >= 0 || source.indexOf('\0') >= 0 || license.indexOf('\0') >= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "文档元数据不得包含 NUL 字符");
        }
        var metadata = new Metadata(title.strip(), source.strip(), license.strip(), visibility);
        var result = service.create(metadata, parse(file), account.id());
        return ResponseEntity.created(URI.create(PATH + "/" + result.documentId())).body(result);
    }

    @GetMapping
    Page<Document> documents(@RequestParam(defaultValue = "0") @Min(0) int page,
                             @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                             @AuthenticationPrincipal AccountPrincipal account) {
        return service.documents(admin(account), page, size);
    }

    @GetMapping("/{id}")
    Document document(@PathVariable UUID id, @AuthenticationPrincipal AccountPrincipal account) {
        return service.document(id, admin(account));
    }

    @PostMapping(path = "/{id}/versions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<UploadResult> addVersion(@PathVariable UUID id, @RequestParam MultipartFile file,
                                            @AuthenticationPrincipal AccountPrincipal account) throws IOException {
        var result = service.addVersion(id, parse(file), account.id());
        if (result.duplicate()) {
            return ResponseEntity.ok(result);
        }
        return ResponseEntity.created(URI.create(PATH + "/" + id + "/versions/" + result.version().id())).body(result);
    }

    @GetMapping("/{id}/versions")
    Page<Version> versions(@PathVariable UUID id, @RequestParam(defaultValue = "0") @Min(0) int page,
                           @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                           @AuthenticationPrincipal AccountPrincipal account) {
        return service.versions(id, admin(account), page, size);
    }

    @GetMapping("/{id}/versions/{versionId}")
    VersionDetail version(@PathVariable UUID id, @PathVariable UUID versionId,
                          @AuthenticationPrincipal AccountPrincipal account) {
        return service.version(id, versionId, admin(account));
    }

    @GetMapping("/{id}/versions/{versionId}/chunks")
    Page<Chunk> chunks(@PathVariable UUID id, @PathVariable UUID versionId,
                       @RequestParam(defaultValue = "0") @Min(0) int page,
                       @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                       @AuthenticationPrincipal AccountPrincipal account) {
        return service.chunks(id, versionId, admin(account), page, size);
    }

    @PostMapping("/{id}/withdraw")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(@PathVariable UUID id) {
        service.withdraw(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID id) {
        service.delete(id);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ProblemDetail> problem(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(error.getBody());
    }

    private DocumentParser.ParsedDocument parse(MultipartFile file) throws IOException {
        try (var input = file.getInputStream()) {
            return parser.parse(file.getOriginalFilename(), file.getContentType(), input);
        }
    }

    private static boolean admin(AccountPrincipal account) {
        return account.getAuthorities().stream().anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"));
    }
}
