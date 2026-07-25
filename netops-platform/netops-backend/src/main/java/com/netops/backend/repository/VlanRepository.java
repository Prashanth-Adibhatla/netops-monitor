package com.netops.backend.repository;

import com.netops.backend.entity.Vlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface VlanRepository extends JpaRepository<Vlan, Long> {
    Optional<Vlan> findByVlanNumber(Integer vlanNumber);
}
