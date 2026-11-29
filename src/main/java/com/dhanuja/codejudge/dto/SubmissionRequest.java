package com.dhanuja.codejudge.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SubmissionRequest(
        @NotNull Long problemId,
        @NotBlank String sourceCode,
        @NotBlank String language) {
}