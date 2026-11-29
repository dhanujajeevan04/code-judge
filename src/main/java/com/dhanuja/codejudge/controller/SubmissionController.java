package com.dhanuja.codejudge.controller;

import com.dhanuja.codejudge.dto.SubmissionRequest;
import com.dhanuja.codejudge.model.Problem;
import com.dhanuja.codejudge.model.Submission;
import com.dhanuja.codejudge.repository.ProblemRepository;
import com.dhanuja.codejudge.repository.SubmissionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/submissions")
@RequiredArgsConstructor
public class SubmissionController {

    private final ProblemRepository problemRepository;
    private final SubmissionRepository submissionRepository;

    @PostMapping
    public Submission submit(@RequestBody SubmissionRequest request) {
        Problem problem = problemRepository.findById(request.problemId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found"));

        Submission submission = new Submission();
        submission.setProblem(problem);
        submission.setSourceCode(request.sourceCode());
        submission.setLanguage(request.language());
        return submissionRepository.save(submission);
    }

    @GetMapping("/{id}")
    public Submission getSubmission(@PathVariable Long id) {
        return submissionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Submission not found"));
    }
}