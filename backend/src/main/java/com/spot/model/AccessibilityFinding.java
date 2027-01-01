package com.spot.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "accessibility_findings", indexes = {
        @Index(name = "idx_a11y_finding_scan", columnList = "scan_id"),
        @Index(name = "idx_a11y_finding_impact", columnList = "impact")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AccessibilityFinding {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scan_id", nullable = false)
    private Scan scan;

    @Column(nullable = false, length = 100)
    private String ruleId;

    @Column(nullable = false, length = 24)
    private String impact; // critical, serious, moderate, minor

    @Column(nullable = false, length = 32)
    private String category; // Contrast, ARIA, Labels, Keyboard, Structure

    @Column(nullable = false, length = 255)
    private String title;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String description;

    @Column(length = 1024)
    private String helpUrl;

    @Column(length = 1024)
    private String pageUrl;

    @Column(columnDefinition = "TEXT")
    private String targetSelector;

    @Column(columnDefinition = "TEXT")
    private String htmlSnippet;

    @Column(columnDefinition = "TEXT")
    private String fixSuggestion;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
