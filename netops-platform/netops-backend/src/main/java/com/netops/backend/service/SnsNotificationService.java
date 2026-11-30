package com.netops.backend.service;

import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.netops.backend.entity.SnsMessage;
import com.netops.backend.repository.SnsMessageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.NoSuchElementException;

/**
 * Custom Supervisor Notification Service (SNS).
 *
 * Security design: FCM is used ONLY as a silent/data-only push trigger - it never
 * carries incident content. In local/simulator mode (when Firebase is unconfigured
 * or the supervisor has no registered device token), delivery is recorded locally
 * so the supervisor's authenticated incident feed and MCP tools still receive it.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SnsNotificationService {

    private final ObjectProvider<FirebaseMessaging> firebaseMessagingProvider;
    private final SnsMessageRepository snsMessageRepository;

    @Value("${netops.firebase.simulator-fallback:true}")
    private boolean simulatorFallback;

    @Transactional
    public void dispatchById(Long snsMessageId) throws FirebaseMessagingException {
        SnsMessage message = snsMessageRepository.findById(snsMessageId)
                .orElseThrow(() -> new NoSuchElementException("SNS message not found: " + snsMessageId));
        dispatch(message);
    }

    @Transactional
    public void dispatch(SnsMessage message) throws FirebaseMessagingException {
        FirebaseMessaging firebaseMessaging = firebaseMessagingProvider.getIfAvailable();
        String fcmToken = message.getSupervisor().getFcmToken();

        if (firebaseMessaging == null || fcmToken == null || fcmToken.isBlank()) {
            if (simulatorFallback) {
                message.setStatus(SnsMessage.DeliveryStatus.DELIVERED);
                message.setDeliveredAt(Instant.now());
                snsMessageRepository.save(message);
                log.info("Simulated SNS delivery for message {} to supervisor {} (VLAN {})",
                        message.getId(),
                        message.getSupervisor().getUsername(),
                        message.getIncident().getVlan().getVlanNumber());
                return;
            }
            throw new IllegalStateException(
                    "Supervisor " + message.getSupervisor().getId() + " has no registered FCM token");
        }

        // Data-only message - no "notification" payload, so no content is visible
        // in the OS notification tray or carried through Google's FCM servers.
        Message fcmMessage = Message.builder()
                .setToken(fcmToken)
                .putData("type", "INCIDENT_TRIGGER")
                .putData("snsMessageId", message.getId().toString())
                .putData("incidentId", message.getIncident().getId().toString())
                .build();

        firebaseMessaging.send(fcmMessage);

        message.setStatus(SnsMessage.DeliveryStatus.DELIVERED);
        message.setDeliveredAt(Instant.now());
        snsMessageRepository.save(message);

        log.info("Silent FCM trigger dispatched for SNS message {} to supervisor {}",
                message.getId(), message.getSupervisor().getId());
    }
}
