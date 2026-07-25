package com.netops.backend.repository;

import com.netops.backend.entity.SnsMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SnsMessageRepository extends JpaRepository<SnsMessage, Long> {
    List<SnsMessage> findBySupervisorIdOrderByCreatedAtDesc(Long supervisorId);
    List<SnsMessage> findByStatus(SnsMessage.DeliveryStatus status);
    List<SnsMessage> findByIncidentId(Long incidentId);
}
