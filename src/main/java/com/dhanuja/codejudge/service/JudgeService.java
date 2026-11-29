package com.dhanuja.codejudge.service;

import com.dhanuja.codejudge.model.Problem;
import com.dhanuja.codejudge.model.Submission;
import com.dhanuja.codejudge.model.SubmissionStatus;
import com.dhanuja.codejudge.model.TestCase;
import com.dhanuja.codejudge.repository.SubmissionRepository;
import com.dhanuja.codejudge.repository.TestCaseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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

@Slf4j
@Service
@RequiredArgsConstructor
public class JudgeService {

    private static final String IMAGE = "eclipse-temurin:17-jdk";
    private static final int MAX_OUTPUT_BYTES = 1_048_576;

    private final TestCaseRepository testCaseRepository;
    private final SubmissionRepository submissionRepository;

    public Submission judge(Submission submission) {
        Path dir = null;
        try {
            Problem problem = submission.getProblem();
            List<TestCase> testCases = testCaseRepository.findByProblemId(problem.getId());

            submission.setStatus(SubmissionStatus.RUNNING);
            submissionRepository.save(submission);

            dir = Files.createTempDirectory("judge-");
            Files.writeString(dir.resolve("Main.java"), submission.getSourceCode());

            // Step 1: compile
            ProcessResult compile = run(dockerCommand(dir, "javac Main.java"), 60);
            if (compile.timedOut()) {
                log.error("Compile step timed out for submission {}", submission.getId());
                return finish(submission, SubmissionStatus.INTERNAL_ERROR, null);
            }
            if (compile.exitCode() != 0) {
                // javac errors always mention "Main.java:<line>"; anything else is not the user's fault
                if (compile.stderr().contains("Main.java:")) {
                    return finish(submission, SubmissionStatus.COMPILATION_ERROR, null);
                }
                log.error("Compile step failed unexpectedly for submission {}: {}",
                        submission.getId(), compile.stderr());
                return finish(submission, SubmissionStatus.INTERNAL_ERROR, null);
            }

            // Step 2: run every test case
            int seconds = Math.max(1, (int) Math.ceil(problem.getTimeLimitMs() / 1000.0));
            long slowestMs = 0;
            for (TestCase testCase : testCases) {
                String input = testCase.getInput() == null ? "" : testCase.getInput();
                String expected = testCase.getExpectedOutput() == null ? "" : testCase.getExpectedOutput();
                Files.writeString(dir.resolve("input.txt"), input);

                long start = System.nanoTime();
                ProcessResult result = run(
                        dockerCommand(dir, "timeout " + seconds + " java Main < input.txt"),
                        seconds + 15);
                long elapsedMs = (System.nanoTime() - start) / 1_000_000;
                slowestMs = Math.max(slowestMs, elapsedMs);

                if (result.timedOut() || result.exitCode() == 124) {
                    return finish(submission, SubmissionStatus.TIME_LIMIT_EXCEEDED, null);
                }
                if (result.exitCode() >= 125 && result.exitCode() <= 127) {
                    log.error("Run step failed unexpectedly for submission {}: {}",
                            submission.getId(), result.stderr());
                    return finish(submission, SubmissionStatus.INTERNAL_ERROR, null);
                }
                if (result.exitCode() != 0) {
                    return finish(submission, SubmissionStatus.RUNTIME_ERROR, null);
                }
                if (!result.stdout().trim().equals(expected.trim())) {
                    return finish(submission, SubmissionStatus.WRONG_ANSWER, null);
                }
            }
            return finish(submission, SubmissionStatus.ACCEPTED, (int) slowestMs);

        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.error("Judging submission {} failed", submission.getId(), e);
            return finish(submission, SubmissionStatus.INTERNAL_ERROR, null);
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