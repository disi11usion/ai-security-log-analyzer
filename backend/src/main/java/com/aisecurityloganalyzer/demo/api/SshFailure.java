package com.aisecurityloganalyzer.demo.api;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

record SshFailure(
        @Size(min = 1, max = 128) String externalEventId,
        @NotNull OffsetDateTime eventTime,
        @NotNull @Pattern(regexp = "[0-9a-fA-F:.]{2,45}") String sourceIp
) {
}
