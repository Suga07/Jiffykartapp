package com.jiffikart.backend.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

import java.io.ByteArrayInputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

@Configuration
public class FirebaseConfig {

    private static final Logger logger = LoggerFactory.getLogger(FirebaseConfig.class);

    @Value("${firebase.credentials.json:}")
    private String firebaseCredentialsJson;

    @Value("${firebase.credentials.path:}")
    private String firebaseCredentialsPath;

    @PostConstruct
    public void initialize() {
        try {
            if (!FirebaseApp.getApps().isEmpty()) {
                return;
            }

            InputStream serviceAccountStream = null;
            if (firebaseCredentialsJson != null && !firebaseCredentialsJson.isBlank()) {
                serviceAccountStream = new ByteArrayInputStream(firebaseCredentialsJson.getBytes(StandardCharsets.UTF_8));
            } else if (firebaseCredentialsPath != null && !firebaseCredentialsPath.isBlank()) {
                serviceAccountStream = new FileInputStream(firebaseCredentialsPath);
            }

            if (serviceAccountStream == null) {
                logger.warn("Firebase credentials not configured (FIREBASE_CREDENTIALS_JSON / FIREBASE_CREDENTIALS_PATH). FCM push notifications are disabled.");
                return;
            }

            try (InputStream stream = serviceAccountStream) {
                FirebaseOptions options = FirebaseOptions.builder()
                        .setCredentials(GoogleCredentials.fromStream(stream))
                        .build();
                FirebaseApp.initializeApp(options);
                logger.info("FirebaseApp initialized successfully for FCM push notifications.");
            }
        } catch (Exception e) {
            logger.error("Failed to initialize FirebaseApp: {}", e.getMessage(), e);
        }
    }

    public boolean isInitialized() {
        return !FirebaseApp.getApps().isEmpty();
    }
}
