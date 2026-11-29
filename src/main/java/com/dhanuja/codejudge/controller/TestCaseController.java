package com.dhanuja.codejudge.controller;

import com.dhanuja.codejudge.model.Problem;
import com.dhanuja.codejudge.model.TestCase;
import com.dhanuja.codejudge.repository.ProblemRepository;
import com.dhanuja.codejudge.repository.TestCaseRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/problems/{problemId}/testcases")
@RequiredArgsConstructor
public class TestCaseController {

    private final ProblemRepository problemRepository;
    private final TestCaseRepository testCaseRepository;

    @PostMapping
    public TestCase addTestCase(@PathVariable Long problemId, @Valid @RequestBody TestCase testCase) {
        Problem problem = problemRepository.findById(problemId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found"));
        testCase.setProblem(problem);
        return testCaseRepository.save(testCase);
    }

    @GetMapping
    public List<TestCase> getTestCases(@PathVariable Long problemId) {
        if (!problemRepository.existsById(problemId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found");
        }
        return testCaseRepository.findByProblemIdAndSampleTrue(problemId);
    }
}