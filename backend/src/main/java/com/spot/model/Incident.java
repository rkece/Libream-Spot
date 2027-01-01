package com.spot.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "incidents", indexes = {
        @Index(name = "idx_incidents_scan", columnList = "scan_id"),
        @Index(name = "idx_incidents_severity", columnList = "severity")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Incident {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scan_id", nullable = false)
    private Scan scan;

    @Column(nullable = false, length = 255)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Severity severity;

    @Column(length = 512)
    private String primaryRoute;

    @Column(length = 512)
    private String primaryEndpoint;

    @Column(columnDefinition = "TEXT")
    private String correlationReason;

    @OneToMany(mappedBy = "incident", fetch = FetchType.LAZY)
    @OrderBy("timestamp ASC")
    @Builder.Default
    private List<Finding> findings = new ArrayList<>();

    // AI Root Cause Analysis (strict JSON schema fields persisted)
    @Column(columnDefinition = "TEXT")
    private String rootCause;

    private Double confidenceScore;

    @Column(columnDefinition = "TEXT")
    private String uncertaintyNotes;

    @Column(columnDefinition = "TEXT")
    private String evidenceSummary;

    @Column(columnDefinition = "TEXT")
    private String impactAnalysis;

    /**
     * JSON array of prioritized recommendation objects.
     */
    @Column(columnDefinition = "TEXT")
    private String recommendationsJson;

    @Column(nullable = false)
    @Builder.Default
    private boolean aiGenerated = false;

    @Column(length = 80)
    private String aiModel;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
