package com.netops.backend.controller;

import com.netops.backend.service.ResilienceQueueService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Polled by the Desktop frontend to render the "dependencies unreachable / incidents
 * queued" alert banner, per the resilience architecture decision.
 */
@RestController
@RequestMapping("/api/health")
@RequiredArgsConstructor
public class DesktopHealthController {

    private final ResilienceQueueService resilienceQueueService;

    @GetMapping("/resilience-status")
    public ResponseEntity<Map<String, Object>> getResilienceStatus() {
        return ResponseEntity.ok(Map.of(
                "alertActive", resilienceQueueService.isDesktopAlertActive(),
                "queuedMessageCount", resilienceQueueService.queueSize()
        ));
    }
}
