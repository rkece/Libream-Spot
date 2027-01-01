package com.spot.repository;

import com.spot.model.SecurityFinding;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SecurityFindingRepository extends JpaRepository<SecurityFinding, UUID> {
    List<SecurityFinding> findByScanIdOrderByPassedAscSeverityDesc(UUID scanId);
    void deleteByScanId(UUID scanId);
}
