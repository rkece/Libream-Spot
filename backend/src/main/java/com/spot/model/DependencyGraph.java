package com.spot.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "dependency_graphs", indexes = {
        @Index(name = "idx_dep_graph_scan", columnList = "scan_id", unique = true)
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DependencyGraph {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scan_id", nullable = false, unique = true)
    private Scan scan;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String nodesJson;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String edgesJson;

    @Column(nullable = false)
    @Builder.Default
    private int pageCount = 0;

    @Column(nullable = false)
    @Builder.Default
    private int apiCount = 0;

    @Column(nullable = false)
    @Builder.Default
    private int resourceCount = 0;

    @Column(nullable = false)
    @Builder.Default
    private int errorNodeCount = 0;

    @Column(nullable = false)
    @Builder.Default
    private int edgeCount = 0;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
