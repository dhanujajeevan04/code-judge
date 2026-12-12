package com.dhanuja.codejudge.service;

public record ExecutionResult(int exitCode, String stdout, String stderr, boolean timedOut) {
}