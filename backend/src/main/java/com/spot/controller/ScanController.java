package com.spot.controller;

import com.spot.dto.ScanDtos;
import com.spot.service.ScanEventPublisher;
import com.spot.service.ScanService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/scans")
@RequiredArgsConstructor
public class ScanController {

    private final ScanService scanService;
    private final ScanEventPublisher eventPublisher;

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ScanDtos.ScanSummaryResponse startScan(@Valid @RequestBody ScanDtos.StartScanRequest request) {
        return scanService.startScan(request);
    }

    @GetMapping
    public List<ScanDtos.ScanSummaryResponse> list(@RequestParam(required = false) UUID projectId) {
        return scanService.listAll(projectId);
    }

    @GetMapping("/{id}")
    public ScanDtos.ScanDetailResponse getDetail(@PathVariable UUID id) {
        return scanService.getDetail(id);
    }

    @PostMapping("/{id}/cancel")
    public ScanDtos.ScanSummaryResponse cancel(@PathVariable UUID id) {
        return scanService.cancelScan(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        scanService.deleteScan(id);
    }

    @GetMapping(path = "/{id}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamEvents(@PathVariable UUID id) {
        return eventPublisher.subscribe(id);
    }

    @GetMapping("/{id}/logs")
    public List<ScanDtos.ScanEventDto> getLogs(@PathVariable UUID id) {
        return eventPublisher.getHistory(id);
    }

    @GetMapping("/logs/by-user")
    public List<com.spot.model.ScanLog> getLogsByUser(@RequestParam String userCode) {
        return eventPublisher.getLogsByUserCode(userCode);
    }
}
