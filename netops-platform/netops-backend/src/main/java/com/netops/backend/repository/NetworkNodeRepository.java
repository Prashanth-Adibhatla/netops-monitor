package com.netops.backend.repository;

import com.netops.backend.entity.NetworkNode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface NetworkNodeRepository extends JpaRepository<NetworkNode, Long> {
    Optional<NetworkNode> findByHostname(String hostname);
    List<NetworkNode> findByLastHeartbeatBeforeAndStatusNot(Instant threshold, NetworkNode.NodeStatus status);
    List<NetworkNode> findByVlanId(Long vlanId);
}
