package com.netops.auth.service;

import com.netops.auth.dto.LoginRequest;
import com.netops.auth.dto.LoginResponse;
import com.netops.auth.entity.Supervisor;
import com.netops.auth.repository.SupervisorRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.NoSuchElementException;

/**
 * Verifies supervisor credentials against the shared PostgreSQL `supervisors` table
 * and issues a JWT signed with the same RSA keypair the Authorization Server uses
 * for service tokens - so both token types validate against one JWKS endpoint.
 *
 * The issued token carries a `supervisorId` claim, which netops-backend reads
 * directly (see IncidentController) to scope every request to that supervisor's
 * own incidents - this is what prevents a supervisor from pulling another VLAN's
 * incident data even with a valid, correctly-signed token.
 */
@Service
@RequiredArgsConstructor
public class SupervisorAuthService {

    private final SupervisorRepository supervisorRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;

    private static final Duration TOKEN_TTL = Duration.ofHours(8);

    public LoginResponse login(LoginRequest request) {
        Supervisor supervisor = supervisorRepository.findByUsername(request.getUsername())
                .orElseThrow(() -> new NoSuchElementException("Invalid username or password"));

        if (!passwordEncoder.matches(request.getPassword(), supervisor.getPasswordHash())) {
            throw new NoSuchElementException("Invalid username or password");
        }

        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("http://auth-server:9000")
                .issuedAt(now)
                .expiresAt(now.plus(TOKEN_TTL))
                .subject(supervisor.getUsername())
                .claim("supervisorId", supervisor.getId())
                .claim("vlanId", supervisor.getVlanId())
                .claim("scope", "supervisor.app")
                .build();

        String token = jwtEncoder.encode(
                JwtEncoderParameters.from(JwsHeader.with(org.springframework.security.oauth2.jose.jws.SignatureAlgorithm.RS256).build(), claims)
        ).getTokenValue();

        return LoginResponse.builder()
                .accessToken(token)
                .tokenType("Bearer")
                .expiresInSeconds(TOKEN_TTL.toSeconds())
                .supervisorId(supervisor.getId())
                .vlanId(supervisor.getVlanId())
                .build();
    }
}
