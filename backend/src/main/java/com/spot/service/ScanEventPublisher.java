package com.spot.service;

import com.spot.dto.ScanDtos;
import com.spot.model.ScanLog;
import com.spot.repository.ScanLogRepository;
import com.spot.repository.ScanRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * In-memory SSE hub backed by persistent PostgreSQL scan_logs storage.
 * Streams real-time scan status transitions and live Playwright telemetry logs
 * to Electron/React clients while indexing every row by user_id and user_code (e.g. SP_01).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ScanEventPublisher {

    private static final int MAX_HISTORY_PER_SCAN = 200;
    private static final long SSE_TIMEOUT_MS = 180_000L;

    private final ScanLogRepository scanLogRepository;
    private final ScanRepository scanRepository;

    private final Map<UUID, List<SseEmitter>> emitters = new ConcurrentHashMap<>();
    private final Map<UUID, List<ScanDtos.ScanEventDto>> history = new ConcurrentHashMap<>();
    private final Map<UUID, OwnerRef> ownerCache = new ConcurrentHashMap<>();

    private record OwnerRef(UUID userId, String userCode) {}

    public SseEmitter subscribe(UUID scanId) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        emitters.computeIfAbsent(scanId, k -> new CopyOnWriteArrayList<>()).add(emitter);

        Runnable cleanup = () -> remove(scanId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(e -> cleanup.run());

        // Replay existing buffered events for this scan
        List<ScanDtos.ScanEventDto> past = history.get(scanId);
        if (past != null) {
            for (ScanDtos.ScanEventDto event : past) {
                if (!send(emitter, event)) {
                    remove(scanId, emitter);
                    break;
                }
            }
        }
        return emitter;
    }

    public List<ScanDtos.ScanEventDto> getHistory(UUID scanId) {
        List<ScanDtos.ScanEventDto> cached = history.get(scanId);
        if (cached != null && !cached.isEmpty()) {
            return List.copyOf(cached);
        }
        return scanLogRepository.findByScanIdOrderByTimestampAsc(scanId).stream()
                .map(l -> new ScanDtos.ScanEventDto(
                        l.getScanId(), l.getStatus(), l.getLevel(), l.getStage(),
                        l.getMessage(), l.getTimestamp(), l.getHealthScore()
                ))
                .toList();
    }

    public List<ScanLog> getLogsByUserCode(String userCode) {
        return scanLogRepository.findTop200ByUserCodeOrderByTimestampDesc(userCode.trim().toUpperCase());
    }

    public void publish(ScanDtos.ScanEventDto event) {
        UUID scanId = event.scanId();
        List<ScanDtos.ScanEventDto> logBuffer = history.computeIfAbsent(scanId, k -> new CopyOnWriteArrayList<>());
        logBuffer.add(event);
        while (logBuffer.size() > MAX_HISTORY_PER_SCAN) {
            logBuffer.remove(0);
        }

        // Persist durably into single indexed scan_logs table with user_code (e.g. SP_01)
        try {
            OwnerRef owner = ownerCache.computeIfAbsent(scanId, this::resolveOwner);
            scanLogRepository.save(ScanLog.builder()
                    .scanId(scanId)
                    .userId(owner.userId())
                    .userCode(owner.userCode())
                    .status(event.status())
                    .level(event.level())
                    .stage(event.stage())
                    .message(event.message())
                    .healthScore(event.healthScore())
                    .timestamp(event.timestamp())
                    .build());
        } catch (Exception e) {
            log.debug("Failed to persist scan log for {}: {}", scanId, e.getMessage());
        }

        List<SseEmitter> subs = emitters.get(scanId);
        if (subs == null || subs.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : subs) {
            if (!send(emitter, event)) {
                remove(scanId, emitter);
            }
        }
    }

    public void complete(UUID scanId) {
        ownerCache.remove(scanId);
        List<SseEmitter> subs = emitters.remove(scanId);
        if (subs == null) return;
        for (SseEmitter emitter : subs) {
            try {
                emitter.complete();
            } catch (Exception ignored) {
                // Already closed
            }
        }
    }

    private OwnerRef resolveOwner(UUID scanId) {
        try {
            List<Object[]> rows = scanRepository.findOwnerInfoByScanId(scanId);
            if (!rows.isEmpty() && rows.get(0) != null && rows.get(0)[0] != null) {
                Object[] row = rows.get(0);
                return new OwnerRef((UUID) row[0], row[1] != null ? String.valueOf(row[1]) : null);
            }
        } catch (Exception ignored) {
            // Leave owner metadata null if scan has no owner linked
        }
        return new OwnerRef(null, null);
    }

    private boolean send(SseEmitter emitter, ScanDtos.ScanEventDto event) {
        try {
            emitter.send(SseEmitter.event()
                    .name("scan-event")
                    .data(event));
            return true;
        } catch (IOException | IllegalStateException e) {
            return false;
        }
    }

    private void remove(UUID scanId, SseEmitter emitter) {
        List<SseEmitter> list = emitters.get(scanId);
        if (list != null) {
            list.remove(emitter);
            if (list.isEmpty()) {
                emitters.remove(scanId);
            }
        }
    }
}
