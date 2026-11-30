package com.netops.backend.controller;

import com.netops.backend.entity.Supervisor;
import com.netops.backend.entity.Vlan;
import com.netops.backend.repository.SupervisorRepository;
import com.netops.backend.repository.VlanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/** Admin & Supervisor management surface for VLAN <-> Supervisor assignments */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final VlanRepository vlanRepository;
    private final SupervisorRepository supervisorRepository;
    private final PasswordEncoder passwordEncoder;

    @GetMapping("/vlans")
    public ResponseEntity<List<Vlan>> listVlans() {
        return ResponseEntity.ok(vlanRepository.findAll());
    }

    @PostMapping("/vlans")
    public ResponseEntity<Vlan> createVlan(@RequestBody Vlan vlan) {
        return ResponseEntity.ok(vlanRepository.save(vlan));
    }

    @GetMapping("/supervisors")
    public ResponseEntity<List<Map<String, Object>>> listSupervisors() {
        return ResponseEntity.ok(supervisorRepository.findAll().stream()
                .map(this::toSupervisorDto)
                .toList());
    }

    @PostMapping("/supervisors")
    public ResponseEntity<Map<String, Object>> createSupervisor(@RequestBody Map<String, Object> body) {
        Long vlanId = Long.valueOf(body.get("vlanId").toString());
        Vlan vlan = vlanRepository.findById(vlanId)
                .orElseThrow(() -> new NoSuchElementException("VLAN not found: " + vlanId));

        String rawPassword = body.getOrDefault("password", "netops123").toString();

        Supervisor supervisor = Supervisor.builder()
                .name(body.get("name").toString())
                .email(body.get("email").toString())
                .phoneNumber(body.get("phoneNumber") != null ? body.get("phoneNumber").toString() : null)
                .fcmToken(body.get("fcmToken") != null ? body.get("fcmToken").toString() : null)
                .username(body.get("username").toString())
                .passwordHash(passwordEncoder.encode(rawPassword))
                .vlan(vlan)
                .build();

        return ResponseEntity.ok(toSupervisorDto(supervisorRepository.save(supervisor)));
    }

    /** Supports partial updates (e.g. mobile app registering { fcmToken } only) */
    @PutMapping("/supervisors/{id}")
    public ResponseEntity<Map<String, Object>> updateSupervisor(
            @PathVariable Long id,
            @RequestBody Map<String, Object> updated) {
        Supervisor existing = supervisorRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Supervisor not found: " + id));

        if (updated.containsKey("name") && updated.get("name") != null) {
            existing.setName(updated.get("name").toString());
        }
        if (updated.containsKey("email") && updated.get("email") != null) {
            existing.setEmail(updated.get("email").toString());
        }
        if (updated.containsKey("phoneNumber")) {
            existing.setPhoneNumber(updated.get("phoneNumber") != null ? updated.get("phoneNumber").toString() : null);
        }
        if (updated.containsKey("fcmToken")) {
            existing.setFcmToken(updated.get("fcmToken") != null ? updated.get("fcmToken").toString() : null);
        }
        if (updated.containsKey("vlanId") && updated.get("vlanId") != null) {
            Long vlanId = Long.valueOf(updated.get("vlanId").toString());
            Vlan vlan = vlanRepository.findById(vlanId)
                    .orElseThrow(() -> new NoSuchElementException("VLAN not found: " + vlanId));
            existing.setVlan(vlan);
        }
        if (updated.containsKey("password") && updated.get("password") != null) {
            existing.setPasswordHash(passwordEncoder.encode(updated.get("password").toString()));
        }

        return ResponseEntity.ok(toSupervisorDto(supervisorRepository.save(existing)));
    }

    private Map<String, Object> toSupervisorDto(Supervisor s) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", s.getId());
        dto.put("name", s.getName());
        dto.put("email", s.getEmail());
        dto.put("phoneNumber", s.getPhoneNumber());
        dto.put("fcmToken", s.getFcmToken());
        dto.put("username", s.getUsername());
        dto.put("vlan", Map.of(
                "id", s.getVlan().getId(),
                "vlanNumber", s.getVlan().getVlanNumber(),
                "name", s.getVlan().getName()
        ));
        return dto;
    }
}
