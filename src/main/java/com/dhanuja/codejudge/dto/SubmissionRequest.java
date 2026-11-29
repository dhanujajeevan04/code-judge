package com.dhanuja.codejudge.dto;

public record SubmissionRequest(Long problemId, String sourceCode, String language) {
}