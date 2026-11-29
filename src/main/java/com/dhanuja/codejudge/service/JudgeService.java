package com.dhanuja.codejudge.service;

import com.dhanuja.codejudge.model.Problem;
import com.dhanuja.codejudge.model.Submission;
import com.dhanuja.codejudge.model.SubmissionStatus;
import com.dhanuja.codejudge.model.TestCase;
import com.dhanuja.codejudge.repository.SubmissionRepository;
import com.dhanuja.codejudge.repository.TestCaseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class JudgeService {

    private static final String IMAGE = "eclipse-temurin:17-jdk";
    private static final int MAX_OUTPUT_BYTES = 1_048_576;

    private final TestCaseRepository testCaseRepository;
    private final SubmissionRepository submissionRepository;

    public Submission judge(Submission submission) {
        Problem problem = submission.getProblem();
        List<TestCase> testCases = testCaseRepository.findByProblemId(problem.getId());

        submission.setStatus(SubmissionStatus.RUNNING);
        submissionRepository.save(submission);

        Path dir = null;
        try {
            dir = Files.createTempDirectory("judge-");
            Files.writeString(dir.resolve("Main.java"), submission.getSourceCode());

            // Step 1: compile
            ProcessResult compile = run(dockerCommand(dir, "javac Main.java"), 60);
            if (compile.timedOut() || compile.exitCode() != 0) {
                return finish(submission, SubmissionStatus.COMPILATION_ERROR, null);
            }

            // Step 2: run every test case
            int seconds = Math.max(1, (int) Math.ceil(problem.getTimeLimitMs() / 1000.0));
            long slowestMs = 0;
            for (TestCase testCase : testCases) {
                Files.writeString(dir.resolve("input.txt"), testCase.getInput());

                long start = System.nanoTime();
                ProcessResult result = run(
                        dockerCommand(dir, "timeout " + seconds + " java Main < input.txt"),
                        seconds + 15);
                long elapsedMs = (System.nanoTime() - start) / 1_000_000;
                slowestMs = Math.max(slowestMs, elapsedMs);

                if (result.timedOut() || result.exitCode() == 124) {
                    return finish(submission, SubmissionStatus.TIME_LIMIT_EXCEEDED, null);
                }
                if (result.exitCode() != 0) {
                    return finish(submission, SubmissionStatus.RUNTIME_ERROR, null);
                }
                if (!result.stdout().trim().equals(testCase.getExpectedOutput().trim())) {
                    return finish(submission, SubmissionStatus.WRONG_ANSWER, null);
                }
            }
            return finish(submission, SubmissionStatus.ACCEPTED, (int) slowestMs);

        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            submission.setStatus(SubmissionStatus.PENDING);
            submissionRepository.save(submission);
            throw new IllegalStateException("Judging failed: " + e.getMessage(), e);
        } finally {
            deleteQuietly(dir);
        }
    }

    private Submission finish(Submission submission, SubmissionStatus status, Integer runtimeMs) {
        submission.setStatus(status);
        submission.setRuntimeMs(runtimeMs);
        return submissionRepository.save(submission);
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

    private ProcessResult run(List<String> command, long timeoutSeconds)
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
                return new ProcessResult(-1, "", "", true);
            }
            return new ProcessResult(process.exitValue(), readLimited(out), readLimited(err), false);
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

    private void deleteQuietly(Path dir) {
        if (dir == null) {
            return;
        }
        try (Stream<Path> paths = Files.walk(dir)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (IOException ignored) {
            // cleanup is best-effort
        }
    }

    private record ProcessResult(int exitCode, String stdout, String stderr, boolean timedOut) {
    }
}