package com.spot.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "performance_reports", indexes = {
        @Index(name = "idx_perf_report_scan", columnList = "scan_id", unique = true)
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PerformanceReport {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scan_id", nullable = false, unique = true)
    private Scan scan;

    private Integer overallScore;
    private Integer loadSpeedScore;
    private Integer apiLatencyScore;
    private Integer coreWebVitalsScore;

    private Long lcpMs;
    private Double cls;
    private Long fcpMs;
    private Long ttfbMs;
    private Long domContentLoadedMs;
    private Long loadEventMs;
    private Long avgApiLatencyMs;
    private Long transferredBytes;
    private Integer totalRequests;

    @Column(columnDefinition = "TEXT")
    private String slowestRequestsJson;

    @Column(columnDefinition = "TEXT")
    private String bottlenecksJson;

    @Column(columnDefinition = "TEXT")
    private String recommendationsJson;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
