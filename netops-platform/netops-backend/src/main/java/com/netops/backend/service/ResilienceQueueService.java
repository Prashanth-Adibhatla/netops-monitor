package com.netops.backend.service;

import com.netops.backend.entity.SnsMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Per architecture decision: if PostgreSQL or the SNS service is unreachable, the
 * Desktop frontend is alerted directly (via /api/health, polled or subscribed to),
 * and failed notification dispatches are queued in-memory until dependencies recover,
 * at which point the queue is flushed automatically.
 *
 * This is intentionally a lightweight in-memory queue (no Kafka/RabbitMQ) given the
 * local-only deployment scope.
 */
@Slf4j
@Service
public class ResilienceQueueService {

    private final Queue<SnsMessage> pendingRetryQueue = new ConcurrentLinkedQueue<>();
    private final AtomicBoolean desktopAlertActive = new AtomicBoolean(false);

    private final SnsNotificationService snsNotificationService;

    public ResilienceQueueService(SnsNotificationService snsNotificationService) {
        this.snsNotificationService = snsNotificationService;
    }

    public void enqueueForRetry(SnsMessage message) {
        message.setStatus(SnsMessage.DeliveryStatus.QUEUED);
        pendingRetryQueue.add(message);
        desktopAlertActive.set(true);
        log.warn("Queued SNS message {} for retry. Queue size: {}", message.getId(), pendingRetryQueue.size());
    }

    /** Polled by DesktopHealthController to render the alert banner */
    public boolean isDesktopAlertActive() {
        return desktopAlertActive.get();
    }

    public int queueSize() {
        return pendingRetryQueue.size();
    }

    /** Attempts to flush the queue every 10 seconds once dependencies recover */
    @Scheduled(fixedRateString = "${netops.resilience.flush-interval-ms:10000}")
    public void flushQueue() {
        if (pendingRetryQueue.isEmpty()) {
            return;
        }

        log.info("Attempting to flush {} queued SNS message(s)", pendingRetryQueue.size());

        SnsMessage message;
        while ((message = pendingRetryQueue.peek()) != null) {
            try {
                snsNotificationService.dispatch(message);
                pendingRetryQueue.poll();
            } catch (Exception ex) {
                log.warn("Dependencies still unavailable, halting flush: {}", ex.getMessage());
                break;
            }
        }

        if (pendingRetryQueue.isEmpty()) {
            desktopAlertActive.set(false);
            log.info("SNS message queue fully flushed - clearing desktop alert");
        }
    }
}
