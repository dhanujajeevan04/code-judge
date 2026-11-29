package com.dhanuja.codejudge.repository;

import com.dhanuja.codejudge.model.Submission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {

    @Query("select s from Submission s join fetch s.problem where s.id = :id")
    Optional<Submission> findByIdWithProblem(@Param("id") Long id);
}