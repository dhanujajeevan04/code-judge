package com.dhanuja.codejudge.repository;

import com.dhanuja.codejudge.model.Submission;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {
}