package com.spot.repository;

import com.spot.model.Scan;
import com.spot.model.ScanStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ScanRepository extends JpaRepository<Scan, UUID> {
    List<Scan> findAllByOrderByCreatedAtDesc();
    List<Scan> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    List<Scan> findByStatusIn(List<ScanStatus> statuses);
    Optional<Scan> findFirstByProjectIdOrderByCreatedAtDesc(UUID projectId);

    @Query("SELECT COUNT(s) FROM Scan s WHERE s.project.id = :projectId")
    long countByProjectId(@Param("projectId") UUID projectId);

    @Query("SELECT u.id, u.userCode FROM Scan s JOIN s.project p LEFT JOIN p.owner u WHERE s.id = :scanId")
    List<Object[]> findOwnerInfoByScanId(@Param("scanId") UUID scanId);
}
