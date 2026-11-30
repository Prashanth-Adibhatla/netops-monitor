package com.netops.backend.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Firebase Admin SDK bootstrap. When the service account secret is absent (e.g. local
 * simulator runs), FirebaseApp is skipped and SnsNotificationService falls back to
 * simulated local delivery rather than failing application startup.
 */
@Slf4j
@Configuration
public class FirebaseConfig {

    @Value("${netops.firebase.service-account-path:/run/secrets/firebase_service_account}")
    private String serviceAccountPath;

    @Bean
    public FirebaseApp firebaseApp() throws IOException {
        File keyFile = new File(serviceAccountPath);
        if (!keyFile.exists() || keyFile.length() == 0) {
            log.warn("Firebase service account not found at {} - running with simulated push delivery", serviceAccountPath);
            return null;
        }

        try (InputStream serviceAccount = new FileInputStream(keyFile)) {
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(serviceAccount))
                    .build();

            if (FirebaseApp.getApps().isEmpty()) {
                return FirebaseApp.initializeApp(options);
            }
            return FirebaseApp.getInstance();
        }
    }

    @Bean
    @ConditionalOnBean(FirebaseApp.class)
    public FirebaseMessaging firebaseMessaging(FirebaseApp firebaseApp) {
        return FirebaseMessaging.getInstance(firebaseApp);
    }
}
