package com.dhanuja.codejudge.service;

import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
public class DockerCodeExecutor implements CodeExecutor {

    private static final String IMAGE = "eclipse-temurin:17-jdk";
    private static final int MAX_OUTPUT_BYTES = 1_048_576;

    @Override
    public ExecutionResult compile(Path dir) throws IOException, InterruptedException {
        return execute(dockerCommand(dir, "javac Main.java"), 60);
    }

    @Override
    public ExecutionResult run(Path dir, int timeLimitSeconds) throws IOException, InterruptedException {
        return execute(
                dockerCommand(dir, "timeout " + timeLimitSeconds + " java Main < input.txt"),
                timeLimitSeconds + 15);
    }

    private List<String> dockerCommand(Path dir, String shellCommand) {
        return List.of(
                "docker", "run", "--rm",
                "--network", "none",
                "--memory", "512m",
                "--cpus", "1",
                "--pids-limit", "64",
                "-v", dir.toAbsolutePath() + ":/code",
                "-w", "/code",
                IMAGE,
                "sh", "-c", shellCommand);
    }

    private ExecutionResult execute(List<String> command, long timeoutSeconds)
            throws IOException, InterruptedException {
        File out = File.createTempFile("judge-out-", ".txt");
        File err = File.createTempFile("judge-err-", ".txt");
        try {
            Process process = new ProcessBuilder(command)
                    .redirectOutput(out)
                    .redirectError(err)
                    .start();
            boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return new ExecutionResult(-1, "", "", true);
            }
            return new ExecutionResult(process.exitValue(), readLimited(out), readLimited(err), false);
        } finally {
            out.delete();
            err.delete();
        }
    }

    private String readLimited(File file) throws IOException {
        try (InputStream in = Files.newInputStream(file.toPath())) {
            return new String(in.readNBytes(MAX_OUTPUT_BYTES), StandardCharsets.UTF_8);
        }
    }
}