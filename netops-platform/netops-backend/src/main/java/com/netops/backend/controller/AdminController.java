package com.netops.backend.controller;

import com.netops.backend.entity.Supervisor;
import com.netops.backend.entity.Vlan;
import com.netops.backend.repository.SupervisorRepository;
import com.netops.backend.repository.VlanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Desktop-only admin surface for managing VLAN <-> Supervisor assignments */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final VlanRepository vlanRepository;
    private final SupervisorRepository supervisorRepository;

    @GetMapping("/vlans")
    public ResponseEntity<List<Vlan>> listVlans() {
        return ResponseEntity.ok(vlanRepository.findAll());
    }

    @PostMapping("/vlans")
    public ResponseEntity<Vlan> createVlan(@RequestBody Vlan vlan) {
        return ResponseEntity.ok(vlanRepository.save(vlan));
    }

    @GetMapping("/supervisors")
    public ResponseEntity<List<Supervisor>> listSupervisors() {
        return ResponseEntity.ok(supervisorRepository.findAll());
    }

    @PostMapping("/supervisors")
    public ResponseEntity<Supervisor> createSupervisor(@RequestBody Supervisor supervisor) {
        return ResponseEntity.ok(supervisorRepository.save(supervisor));
    }

    @PutMapping("/supervisors/{id}")
    public ResponseEntity<Supervisor> updateSupervisor(@PathVariable Long id, @RequestBody Supervisor updated) {
        Supervisor existing = supervisorRepository.findById(id)
                .orElseThrow(() -> new java.util.NoSuchElementException("Supervisor not found: " + id));

        existing.setName(updated.getName());
        existing.setEmail(updated.getEmail());
        existing.setPhoneNumber(updated.getPhoneNumber());
        existing.setFcmToken(updated.getFcmToken());
        existing.setVlan(updated.getVlan());

        return ResponseEntity.ok(supervisorRepository.save(existing));
    }
}
