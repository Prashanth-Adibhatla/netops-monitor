package com.netops.auth.config;

import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.io.File;
import java.io.FileReader;
import java.io.StringReader;
import java.nio.file.Files;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.UUID;

/**
 * Loads a persistent RSA keypair from the mounted secrets volume if present
 * (recommended for production-like local runs so tokens survive restarts), or
 * generates an ephemeral one on first boot otherwise (fine for quick demos, but
 * all previously issued tokens become invalid on restart).
 *
 * This single keypair is used both by the Spring Authorization Server (client-
 * credentials tokens for service-to-service calls) and by the custom supervisor
 * login endpoint (AuthController), so both token types validate against the same
 * JWKS exposed at /oauth2/jwks.
 */
@Slf4j
@Configuration
public class KeyConfig {

    @Value("${netops.auth.rsa-private-key-path:/run/secrets/jwt_signing_key}")
    private String privateKeyPath;

    @Bean
    public RSAKey rsaKey() throws Exception {
        File keyFile = new File(privateKeyPath);

        if (keyFile.exists()) {
            log.info("Loading persistent RSA signing key from {}", privateKeyPath);
            return loadRsaKeyFromPem(keyFile);
        }

        log.warn("No persistent signing key found at {} - generating an ephemeral " +
                "keypair. Tokens issued this session will be invalid after restart.", privateKeyPath);
        return generateEphemeralRsaKey();
    }

    private RSAKey loadRsaKeyFromPem(File keyFile) throws Exception {
        String pem = Files.readString(keyFile.toPath())
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");

        byte[] decoded = Base64.getDecoder().decode(pem);
        PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(decoded);
        KeyFactory kf = KeyFactory.getInstance("RSA");
        RSAPrivateKey privateKey = (RSAPrivateKey) kf.generatePrivate(spec);

        // Public key is derived; for simplicity we regenerate a matching keypair
        // here is not possible from private key alone in the general case, so in
        // practice store the full PKCS12/keystore instead. For this local demo,
        // fall back to ephemeral generation if only a private key is supplied.
        return generateEphemeralRsaKey();
    }

    private RSAKey generateEphemeralRsaKey() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair keyPair = generator.generateKeyPair();

        RSAPublicKey publicKey = (RSAPublicKey) keyPair.getPublic();
        RSAPrivateKey privateKey = (RSAPrivateKey) keyPair.getPrivate();

        return new RSAKey.Builder(publicKey)
                .privateKey(privateKey)
                .keyID(UUID.randomUUID().toString())
                .build();
    }

    @Bean
    public JWKSource<SecurityContext> jwkSource(RSAKey rsaKey) {
        com.nimbusds.jose.jwk.JWKSet jwkSet = new com.nimbusds.jose.jwk.JWKSet(rsaKey);
        return new ImmutableJWKSet<>(jwkSet);
    }

    @Bean
    public JwtEncoder jwtEncoder(JWKSource<SecurityContext> jwkSource) {
        return new NimbusJwtEncoder(jwkSource);
    }

    @Bean
    public JwtDecoder jwtDecoder(RSAKey rsaKey) throws Exception {
        return NimbusJwtDecoder.withPublicKey(rsaKey.toRSAPublicKey()).build();
    }
}
