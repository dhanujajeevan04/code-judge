package com.dhanuja.codejudge.service;

import com.dhanuja.codejudge.model.Submission;
import com.dhanuja.codejudge.repository.SubmissionRepository;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class JudgeQueue {

    private final ThreadPoolExecutor executor;
    private final SubmissionRepository submissionRepository;
    private final JudgeService judgeService;

    public JudgeQueue(SubmissionRepository submissionRepository,
                      JudgeService judgeService,
                      @Value("${judge.workers:2}") int workers,
                      @Value("${judge.queue-capacity:50}") int queueCapacity) {
        this.submissionRepository = submissionRepository;
        this.judgeService = judgeService;
        this.executor = new ThreadPoolExecutor(
                workers, workers, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity));
    }

    /** Adds a submission to the waiting line. Throws RejectedExecutionException if the line is full. */
    public void enqueue(Long submissionId) {
        executor.execute(() -> process(submissionId));
    }

    private void process(Long submissionId) {
        try {
            Submission submission = submissionRepository.findByIdWithProblem(submissionId).orElse(null);
            if (submission == null) {
                log.warn("Submission {} not found, skipping", submissionId);
                return;
            }
            judgeService.judge(submission);
        } catch (Exception e) {
            log.error("Judging submission {} failed", submissionId, e);
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}