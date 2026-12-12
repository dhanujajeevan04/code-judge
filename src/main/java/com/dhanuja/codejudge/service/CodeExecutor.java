package com.dhanuja.codejudge.service;

import java.io.IOException;
import java.nio.file.Path;

public interface CodeExecutor {

    /** Compiles Main.java inside the given directory. */
    ExecutionResult compile(Path dir) throws IOException, InterruptedException;

    /** Runs the compiled program with input.txt as its input, enforcing the time limit. */
    ExecutionResult run(Path dir, int timeLimitSeconds) throws IOException, InterruptedException;
}