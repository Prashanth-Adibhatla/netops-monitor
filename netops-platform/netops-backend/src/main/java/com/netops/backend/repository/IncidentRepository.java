package com.netops.backend.repository;

import com.netops.backend.entity.Incident;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IncidentRepository extends JpaRepository<Incident, Long> {
    List<Incident> findByStatus(Incident.IncidentStatus status);
    List<Incident> findByVlanIdOrderByDetectedAtDesc(Long vlanId);
    List<Incident> findByNodeIdAndStatus(Long nodeId, Incident.IncidentStatus status);
}
