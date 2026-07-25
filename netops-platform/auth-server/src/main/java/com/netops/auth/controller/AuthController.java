package com.netops.auth.controller;

import com.netops.auth.dto.LoginRequest;
import com.netops.auth.dto.LoginResponse;
import com.netops.auth.service.SupervisorAuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.NoSuchElementException;

/**
 * Used by both the Android app (supervisor login) and the Desktop app if it
 * needs supervisor-scoped access. Service-to-service tokens instead go through
 * the standard /oauth2/token client_credentials endpoint provided automatically
 * by the Authorization Server configuration.
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final SupervisorAuthService supervisorAuthService;

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(supervisorAuthService.login(request));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<String> handleInvalidCredentials(NoSuchElementException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ex.getMessage());
    }
}
