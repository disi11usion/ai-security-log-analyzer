package com.aisecurityloganalyzer.anomaly;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/anomalies")
class AnomalyController {
    private final AnomalyQuery queries;

    AnomalyController(AnomalyQuery queries) { this.queries = queries; }

    @GetMapping
    List<AnomalyQuery.Result> list(@RequestParam(defaultValue="0") @Min(0) int page,
                                   @RequestParam(defaultValue="50") @Min(1) @Max(200) int size) {
        return queries.list(page,size);
    }

    @GetMapping("/{id}")
    ResponseEntity<AnomalyQuery.Detail> detail(@PathVariable UUID id,
                                              @RequestParam(defaultValue="0") @Min(0) int page,
                                              @RequestParam(defaultValue="50") @Min(1) @Max(200) int size) {
        return ResponseEntity.of(queries.detail(id,page,size));
    }
}
