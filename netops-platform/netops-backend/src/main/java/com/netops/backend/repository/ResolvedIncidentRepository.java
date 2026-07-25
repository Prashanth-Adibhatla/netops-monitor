package com.netops.backend.repository;

import com.netops.backend.entity.ResolvedIncident;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ResolvedIncidentRepository extends JpaRepository<ResolvedIncident, Long> {
    List<ResolvedIncident> findByVlanNumber(Integer vlanNumber);
}
