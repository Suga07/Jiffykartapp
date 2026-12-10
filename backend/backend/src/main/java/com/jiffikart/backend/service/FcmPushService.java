package com.jiffikart.backend.service;

import com.google.firebase.messaging.*;
import com.jiffikart.backend.config.FirebaseConfig;
import com.jiffikart.backend.repository.UserDeviceTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class FcmPushService {

    private static final Logger logger = LoggerFactory.getLogger(FcmPushService.class);
    private static final int MAX_RETRIES = 3;

    @Autowired
    private FirebaseConfig firebaseConfig;

    @Autowired
    private UserDeviceTokenRepository deviceTokenRepository;

    /**
     * Send multicast push notification to Android, iOS, and Web tokens with retry and stale-token cleanup.
     */
    @Transactional
    public void sendMulticastPush(List<String> tokens, String title, String body, Map<String, String> data) {
        if (tokens == null || tokens.isEmpty()) {
            return;
        }
        if (!firebaseConfig.isInitialized()) {
            logger.debug("Skipping FCM push ({} tokens): FirebaseApp not initialized.", tokens.size());
            return;
        }

        // FCM multicast supports up to 500 tokens per batch
        for (int i = 0; i < tokens.size(); i += 500) {
            List<String> batch = tokens.subList(i, Math.min(i + 500, tokens.size()));
            sendBatchWithRetry(batch, title, body, data);
        }
    }

    private void sendBatchWithRetry(List<String> tokens, String title, String body, Map<String, String> data) {
        List<String> currentTokens = new ArrayList<>(tokens);
        List<String> invalidTokens = new ArrayList<>();

        for (int attempt = 1; attempt <= MAX_RETRIES && !currentTokens.isEmpty(); attempt++) {
            try {
                MulticastMessage message = MulticastMessage.builder()
                        .addAllTokens(currentTokens)
                        .setNotification(Notification.builder()
                                .setTitle(title)
                                .setBody(body)
                                .build())
                        .putAllData(data)
                        .setAndroidConfig(AndroidConfig.builder()
                                .setPriority(AndroidConfig.Priority.HIGH)
                                .setNotification(AndroidNotification.builder()
                                        .setSound("default")
                                        .setChannelId("jiffykart_new_products")
                                        .setClickAction("OPEN_PRODUCT_DETAIL")
                                        .build())
                                .build())
                        .setApnsConfig(ApnsConfig.builder()
                                .setAps(Aps.builder()
                                        .setSound("default")
                                        .setContentAvailable(true)
                                        .setMutableContent(true)
                                        .build())
                                .build())
                        .build();

                BatchResponse response = FirebaseMessaging.getInstance().sendEachForMulticast(message);
                logger.info("FCM multicast attempt {}/{}: {} success, {} failure",
                        attempt, MAX_RETRIES, response.getSuccessCount(), response.getFailureCount());

                if (response.getFailureCount() == 0) {
                    break;
                }

                List<String> retryTokens = new ArrayList<>();
                List<SendResponse> responses = response.getResponses();
                for (int idx = 0; idx < responses.size(); idx++) {
                    SendResponse sr = responses.get(idx);
                    if (!sr.isSuccessful()) {
                        String failedToken = currentTokens.get(idx);
                        FirebaseMessagingException ex = sr.getException();
                        MessagingErrorCode code = ex != null ? ex.getMessagingErrorCode() : null;

                        if (code == MessagingErrorCode.UNREGISTERED || code == MessagingErrorCode.INVALID_ARGUMENT) {
                            invalidTokens.add(failedToken);
                        } else if (code == MessagingErrorCode.UNAVAILABLE || code == MessagingErrorCode.INTERNAL) {
                            retryTokens.add(failedToken);
                        } else {
                            logger.warn("FCM non-retryable failure for token [{}...]: {}",
                                    failedToken.substring(0, Math.min(10, failedToken.length())),
                                    ex != null ? ex.getMessage() : "unknown");
                        }
                    }
                }

                currentTokens = retryTokens;
                if (!currentTokens.isEmpty() && attempt < MAX_RETRIES) {
                    Thread.sleep(500L * attempt);
                }
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                logger.error("FCM multicast batch error on attempt {}: {}", attempt, e.getMessage(), e);
                if (attempt < MAX_RETRIES) {
                    try {
                        Thread.sleep(500L * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }

        if (!invalidTokens.isEmpty()) {
            logger.info("Cleaning up {} expired/invalid FCM tokens", invalidTokens.size());
            deviceTokenRepository.deleteByFcmTokenIn(invalidTokens);
        }
    }
}
