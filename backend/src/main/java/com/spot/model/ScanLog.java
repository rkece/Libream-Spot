package com.spot.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Single indexed table storing persistent scan and system activity logs for all users.
 * Indexed by (user_id, timestamp) and (scan_id, timestamp) so per-user filtering
 * (e.g. WHERE user_code = 'SP_01') stays O(log N) fast without creating dynamic tables per user.
 */
@Entity
@Table(name = "scan_logs", indexes = {
        @Index(name = "idx_scan_logs_scan_ts", columnList = "scanId, timestamp"),
        @Index(name = "idx_scan_logs_user_ts", columnList = "userId, timestamp"),
        @Index(name = "idx_scan_logs_user_code", columnList = "userCode, timestamp")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScanLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID scanId;

    private UUID userId;

    @Column(length = 24)
    private String userCode;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(nullable = false, length = 16)
    private String level;

    @Column(nullable = false, length = 48)
    private String stage;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String message;

    private Integer healthScore;

    @Column(nullable = false)
    private Instant timestamp;

    @PrePersist
    void onCreate() {
        if (timestamp == null) {
            timestamp = Instant.now();
        }
    }
}
