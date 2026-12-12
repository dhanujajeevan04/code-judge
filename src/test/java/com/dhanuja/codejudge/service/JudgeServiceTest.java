package com.dhanuja.codejudge.service;

import com.dhanuja.codejudge.model.Problem;
import com.dhanuja.codejudge.model.Submission;
import com.dhanuja.codejudge.model.SubmissionStatus;
import com.dhanuja.codejudge.model.TestCase;
import com.dhanuja.codejudge.repository.SubmissionRepository;
import com.dhanuja.codejudge.repository.TestCaseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JudgeServiceTest {

    @Mock
    TestCaseRepository testCaseRepository;

    @Mock
    SubmissionRepository submissionRepository;

    @Mock
    CodeExecutor codeExecutor;

    JudgeService judgeService;
    Submission submission;

    @BeforeEach
    void setUp() {
        judgeService = new JudgeService(testCaseRepository, submissionRepository, codeExecutor);

        Problem problem = new Problem();
        problem.setId(1L);
        problem.setTimeLimitMs(2000);
        problem.setMemoryLimitMb(256);

        submission = new Submission();
        submission.setProblem(problem);
        submission.setSourceCode("public class Main {}");
        submission.setLanguage("java");

        lenient().when(submissionRepository.save(any(Submission.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(testCaseRepository.findByProblemId(1L))
                .thenReturn(List.of(testCase("2 3", "5"), testCase("10 20", "30")));
    }

    private TestCase testCase(String input, String expectedOutput) {
        TestCase testCase = new TestCase();
        testCase.setInput(input);
        testCase.setExpectedOutput(expectedOutput);
        return testCase;
    }

    private ExecutionResult ok(String stdout) {
        return new ExecutionResult(0, stdout, "", false);
    }

    @Test
    void accepted_whenEveryOutputMatches() throws Exception {
        when(codeExecutor.compile(any())).thenReturn(ok(""));
        when(codeExecutor.run(any(), anyInt())).thenReturn(ok("5\n"), ok("30\n"));

        Submission result = judgeService.judge(submission);

        assertEquals(SubmissionStatus.ACCEPTED, result.getStatus());
        assertNotNull(result.getRuntimeMs());
    }

    @Test
    void wrongAnswer_whenAnOutputDiffers() throws Exception {
        when(codeExecutor.compile(any())).thenReturn(ok(""));
        when(codeExecutor.run(any(), anyInt())).thenReturn(ok("5"), ok("999"));

        assertEquals(SubmissionStatus.WRONG_ANSWER, judgeService.judge(submission).getStatus());
    }

    @Test
    void compilationError_whenJavacComplainsAboutMainJava() throws Exception {
        when(codeExecutor.compile(any())).thenReturn(
                new ExecutionResult(1, "", "Main.java:1: error: incompatible types", false));

        assertEquals(SubmissionStatus.COMPILATION_ERROR, judgeService.judge(submission).getStatus());
    }

    @Test
    void internalError_whenCompileFailsBecauseDockerIsDown() throws Exception {
        when(codeExecutor.compile(any())).thenReturn(
                new ExecutionResult(125, "", "docker: Cannot connect to the Docker daemon", false));

        assertEquals(SubmissionStatus.INTERNAL_ERROR, judgeService.judge(submission).getStatus());
    }

    @Test
    void runtimeError_whenProgramExitsWithNonZero() throws Exception {
        when(codeExecutor.compile(any())).thenReturn(ok(""));
        when(codeExecutor.run(any(), anyInt())).thenReturn(
                new ExecutionResult(1, "", "Exception in thread main", false));

        assertEquals(SubmissionStatus.RUNTIME_ERROR, judgeService.judge(submission).getStatus());
    }

    @Test
    void timeLimitExceeded_whenTimeoutExitCodeIsReturned() throws Exception {
        when(codeExecutor.compile(any())).thenReturn(ok(""));
        when(codeExecutor.run(any(), anyInt())).thenReturn(new ExecutionResult(124, "", "", false));

        assertEquals(SubmissionStatus.TIME_LIMIT_EXCEEDED, judgeService.judge(submission).getStatus());
    }

    @Test
    void timeLimitExceeded_whenTheProcessItselfTimesOut() throws Exception {
        when(codeExecutor.compile(any())).thenReturn(ok(""));
        when(codeExecutor.run(any(), anyInt())).thenReturn(new ExecutionResult(-1, "", "", true));

        assertEquals(SubmissionStatus.TIME_LIMIT_EXCEEDED, judgeService.judge(submission).getStatus());
    }

    @Test
    void internalError_whenTheExecutorThrows() throws Exception {
        when(codeExecutor.compile(any())).thenThrow(new IOException("docker not found"));

        assertEquals(SubmissionStatus.INTERNAL_ERROR, judgeService.judge(submission).getStatus());
    }
}