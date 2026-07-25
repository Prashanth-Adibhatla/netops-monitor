package com.netops.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.List;

@Entity
@Table(name = "vlans")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Vlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Integer vlanNumber;

    @Column(nullable = false)
    private String name;

    private String description;

    @OneToMany(mappedBy = "vlan", cascade = CascadeType.ALL)
    private List<Supervisor> supervisors;

    @OneToMany(mappedBy = "vlan", cascade = CascadeType.ALL)
    private List<NetworkNode> nodes;
}
