package com.netops.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "nodes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NetworkNode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String hostname;

    @Column(nullable = false)
    private String ipAddress;

    /** GNS3 project/node identifier for API correlation */
    private String gns3NodeId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vlan_id", nullable = false)
    private Vlan vlan;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private NodeStatus status;

    private Instant lastHeartbeat;

    public enum NodeStatus {
        UP, DOWN, DEGRADED, UNKNOWN
    }
}
