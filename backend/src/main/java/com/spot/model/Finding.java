package com.spot.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "findings", indexes = {
        @Index(name = "idx_findings_scan", columnList = "scan_id"),
        @Index(name = "idx_findings_fingerprint", columnList = "fingerprint"),
        @Index(name = "idx_findings_category_severity", columnList = "category, severity"),
        @Index(name = "idx_findings_incident", columnList = "incident_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Finding {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scan_id", nullable = false)
    private Scan scan;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "incident_id")
    private Incident incident;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private FindingCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Severity severity;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String description;

    @Column(length = 1024)
    private String url;

    @Column(length = 512)
    private String endpoint;

    @Column(columnDefinition = "TEXT")
    private String evidence;

    /**
     * Deterministic SHA-256 hash of normalized error type + endpoint/source + core message.
     */
    @Column(nullable = false, length = 64)
    private String fingerprint;

    @Column(nullable = false)
    @Builder.Default
    private int occurrenceCount = 1;

    private Integer httpStatus;

    @Column(length = 32)
    private String resourceType;

    @Column(nullable = false)
    private Instant timestamp;

    @PrePersist
    void onCreate() {
        if (timestamp == null) timestamp = Instant.now();
    }
}
