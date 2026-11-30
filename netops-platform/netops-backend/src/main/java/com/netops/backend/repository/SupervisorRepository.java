package com.netops.backend.repository;

import com.netops.backend.entity.Supervisor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SupervisorRepository extends JpaRepository<Supervisor, Long> {
    List<Supervisor> findByVlanId(Long vlanId);
    Optional<Supervisor> findByUsername(String username);
    Optional<Supervisor> findByVlan_VlanNumber(Integer vlanNumber);
    List<Supervisor> findAllByVlan_VlanNumber(Integer vlanNumber);
}
