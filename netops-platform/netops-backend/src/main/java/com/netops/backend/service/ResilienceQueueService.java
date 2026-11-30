package com.netops.backend.service;

import com.netops.backend.entity.SnsMessage;
import com.netops.backend.repository.SnsMessageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Lightweight in-memory retry queue for failed notification dispatches.
 * Stores message IDs (not detached JPA entities) so retries re-fetch inside a
 * fresh transaction without LazyInitializationException.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResilienceQueueService {

    private final Queue<Long> pendingRetryQueue = new ConcurrentLinkedQueue<>();
    private final AtomicBoolean desktopAlertActive = new AtomicBoolean(false);

    private final SnsNotificationService snsNotificationService;
    private final SnsMessageRepository snsMessageRepository;

    public void enqueueForRetry(SnsMessage message) {
        if (message.getId() == null) {
            return;
        }
        message.setStatus(SnsMessage.DeliveryStatus.QUEUED);
        snsMessageRepository.save(message);
        if (!pendingRetryQueue.contains(message.getId())) {
            pendingRetryQueue.add(message.getId());
        }
        desktopAlertActive.set(true);
        log.warn("Queued SNS message {} for retry. Queue size: {}", message.getId(), pendingRetryQueue.size());
    }

    public boolean isDesktopAlertActive() {
        return desktopAlertActive.get();
    }

    public int queueSize() {
        return pendingRetryQueue.size();
    }

    @Scheduled(fixedRateString = "${netops.resilience.flush-interval-ms:10000}")
    public void flushQueue() {
        if (pendingRetryQueue.isEmpty()) {
            return;
        }

        log.info("Attempting to flush {} queued SNS message(s)", pendingRetryQueue.size());

        Long messageId;
        while ((messageId = pendingRetryQueue.peek()) != null) {
            try {
                snsNotificationService.dispatchById(messageId);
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
