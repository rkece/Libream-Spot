package com.spot.repository;

import com.spot.model.PerformanceReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PerformanceReportRepository extends JpaRepository<PerformanceReport, UUID> {
    Optional<PerformanceReport> findByScanId(UUID scanId);
    void deleteByScanId(UUID scanId);
}
