package com.linkverse.repositories;

import com.linkverse.entities.BenchmarkRun;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.*;

public interface BenchmarkRepository extends JpaRepository<BenchmarkRun, UUID> {
    Optional<BenchmarkRun> findByIdAndOwnerId(UUID id, UUID owner);

    List<BenchmarkRun> findTop20ByOwnerIdOrderByCreatedAtDesc(UUID owner);
}
