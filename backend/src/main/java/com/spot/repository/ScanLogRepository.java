package com.spot.repository;

import com.spot.model.ScanLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ScanLogRepository extends JpaRepository<ScanLog, UUID> {
    List<ScanLog> findByScanIdOrderByTimestampAsc(UUID scanId);
    List<ScanLog> findTop200ByUserCodeOrderByTimestampDesc(String userCode);
    List<ScanLog> findTop200ByUserIdOrderByTimestampDesc(UUID userId);
}
