package com.spot.repository;

import com.spot.model.DependencyGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DependencyGraphRepository extends JpaRepository<DependencyGraph, UUID> {
    Optional<DependencyGraph> findByScanId(UUID scanId);
    void deleteByScanId(UUID scanId);
}
