package com.dhanuja.codejudge.controller;

import com.dhanuja.codejudge.dto.SubmissionRequest;
import com.dhanuja.codejudge.model.Problem;
import com.dhanuja.codejudge.model.Submission;
import com.dhanuja.codejudge.repository.ProblemRepository;
import com.dhanuja.codejudge.repository.SubmissionRepository;
import com.dhanuja.codejudge.repository.TestCaseRepository;
import com.dhanuja.codejudge.service.JudgeQueue;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.concurrent.RejectedExecutionException;

@RestController
@RequestMapping("/api/submissions")
@RequiredArgsConstructor
public class SubmissionController {

    private final ProblemRepository problemRepository;
    private final SubmissionRepository submissionRepository;
    private final TestCaseRepository testCaseRepository;
    private final JudgeQueue judgeQueue;

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Submission submit(@Valid @RequestBody SubmissionRequest request) {
        Problem problem = problemRepository.findById(request.problemId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found"));

        if (testCaseRepository.findByProblemId(problem.getId()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Problem has no test cases");
        }

        Submission submission = new Submission();
        submission.setProblem(problem);
        submission.setSourceCode(request.sourceCode());
        submission.setLanguage(request.language());
        Submission saved = submissionRepository.save(submission);

        try {
            judgeQueue.enqueue(saved.getId());
        } catch (RejectedExecutionException e) {
            submissionRepository.delete(saved);
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Judge queue is full, try again shortly");
        }
        return saved;
    }

    @GetMapping("/{id}")
    public Submission getSubmission(@PathVariable Long id) {
        return submissionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Submission not found"));
    }
}