package com.netops.backend.service;

import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.netops.backend.entity.SnsMessage;
import com.netops.backend.repository.SnsMessageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Custom Supervisor Notification Service (SNS).
 *
 * Security design: FCM is used ONLY as a silent/data-only push trigger - it never
 * carries incident content. The Android app receives the trigger, then authenticates
 * (JWT via the API Gateway) and pulls the full RAG narrative + structured details
 * through IncidentController#getIncidentDetail. This keeps sensitive network/incident
 * data off third-party push payloads entirely.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SnsNotificationService {

    private final FirebaseMessaging firebaseMessaging;
    private final SnsMessageRepository snsMessageRepository;

    public void dispatch(SnsMessage message) throws FirebaseMessagingException {
        String fcmToken = message.getSupervisor().getFcmToken();

        if (fcmToken == null || fcmToken.isBlank()) {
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
