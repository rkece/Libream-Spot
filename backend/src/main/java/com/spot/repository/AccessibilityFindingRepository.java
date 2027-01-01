package com.spot.repository;

import com.spot.model.AccessibilityFinding;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AccessibilityFindingRepository extends JpaRepository<AccessibilityFinding, UUID> {
    List<AccessibilityFinding> findByScanIdOrderByImpactAscRuleIdAsc(UUID scanId);
    void deleteByScanId(UUID scanId);
}
