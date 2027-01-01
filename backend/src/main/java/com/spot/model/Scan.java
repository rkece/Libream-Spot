package com.spot.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "scans", indexes = {
        @Index(name = "idx_scans_project_created", columnList = "project_id, createdAt"),
        @Index(name = "idx_scans_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Scan {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(nullable = false, length = 1024)
    private String targetUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    @Builder.Default
    private ScanStatus status = ScanStatus.QUEUED;

    @Column(nullable = false)
    @Builder.Default
    private int timeoutSeconds = 45;

    @Column(nullable = false)
    @Builder.Default
    private boolean ssrfGuardApplied = true;

    private Integer healthScore;

    /**
     * JSON representation of HealthScoreBreakdown (category scores & deductions).
     */
    @Column(columnDefinition = "TEXT")
    private String scoreBreakdownJson;

    /**
     * JSON representation of NavigationMetrics captured via Playwright.
     */
    @Column(columnDefinition = "TEXT")
    private String navigationMetricsJson;

    @Column(length = 128)
    private String pageTitle;

    @Column(length = 1024)
    private String finalUrl;

    @Column(nullable = false)
    @Builder.Default
    private int totalFindings = 0;

    @Column(nullable = false)
    @Builder.Default
    private int totalIncidents = 0;

    // Phase 2 (Spot Intelligence) summary columns — SQL DEFAULT ensures safe migration on existing rows
    @Column(nullable = false, columnDefinition = "integer default 5")
    @Builder.Default
    private int maxPages = 5;

    @Column(nullable = false, columnDefinition = "integer default 1")
    @Builder.Default
    private int pagesCrawled = 1;

    @Column(nullable = false, columnDefinition = "boolean default false")
    @Builder.Default
    private boolean authorizedSecurityScan = false;

    @Column(length = 4)
    private String securityGrade;

    private Integer securityScore;

    private Integer performanceScore;

    private Integer accessibilityScore;

    @Column(nullable = false, columnDefinition = "integer default 0")
    @Builder.Default
    private int totalSecurityFindings = 0;

    @Column(nullable = false, columnDefinition = "integer default 0")
    @Builder.Default
    private int totalAccessibilityFindings = 0;

    /**
     * JSON representation of unified cross-category Executive Summary ("What to Fix First").
     */
    @Column(columnDefinition = "TEXT")
    private String executiveSummaryJson;

    @Column(nullable = false)
    @Builder.Default
    private boolean aiAnalysisAvailable = false;

    @Column(length = 80)
    private String aiProviderUsed;

    @Column(columnDefinition = "TEXT")
    private String aiSummaryNote;

    @Column(columnDefinition = "TEXT")
    private String errorMessage;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    private Instant startedAt;

    private Instant completedAt;

    private Long durationMs;

    @OneToMany(mappedBy = "scan", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("timestamp ASC")
    @Builder.Default
    private List<Finding> findings = new ArrayList<>();

    @OneToMany(mappedBy = "scan", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("severity DESC, createdAt ASC")
    @Builder.Default
    private List<Incident> incidents = new ArrayList<>();

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
