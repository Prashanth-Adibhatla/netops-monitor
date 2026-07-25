package com.netops.auth.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * Minimal read-mostly mirror of the Supervisor table (shared PostgreSQL instance
 * with netops-backend) - used purely for credential verification and claim lookup
 * during login. Schema/migrations are owned by netops-backend's Flyway scripts.
 */
@Entity
@Table(name = "supervisors")
@Getter
@Setter
public class Supervisor {

    @Id
    private Long id;

    private String name;
    private String email;
    private String username;
    private String passwordHash;

    @Column(name = "vlan_id")
    private Long vlanId;
}
