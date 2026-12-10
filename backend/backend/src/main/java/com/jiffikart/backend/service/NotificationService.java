package com.jiffikart.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jiffikart.backend.dto.NotificationDTO;
import com.jiffikart.backend.entity.*;
import com.jiffikart.backend.repository.NotificationRepository;
import com.jiffikart.backend.repository.ProductRepository;
import com.jiffikart.backend.repository.UserDeviceTokenRepository;
import com.jiffikart.backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class NotificationService {

    private static final Logger logger = LoggerFactory.getLogger(NotificationService.class);

    @Autowired
    private SimpMessagingTemplate messagingTemplate;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private UserDeviceTokenRepository deviceTokenRepository;

    @Autowired
    private FcmPushService fcmPushService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Create and send a notification to a specific user.
     */
    @Transactional
    public void sendNotification(Long userId, String title, String message, String type, String metadata) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) return;

        Notification notification = Notification.builder()
                .recipient(user)
                .recipientRole(user.getRole())
                .title(title)
                .message(message)
                .type(type)
                .metadata(metadata)
                .createdAt(LocalDateTime.now())
                .isRead(false)
                .build();

        Notification saved = notificationRepository.save(notification);
        NotificationDTO dto = convertToDTO(saved);

        // Send real-time update
        System.out.println("STOMP DEBUG: Sending to user " + userId + " on /queue/notifications (Type: " + type + ")");
        messagingTemplate.convertAndSendToUser(
                userId.toString(),
                "/queue/notifications",
                dto
        );
    }

    /**
     * Notify users about product updates.
     */
    @Transactional
    public void notifyProductUpdate(Long productId, String message) {
        // For general topics, we might not persist for every user individually 
        // unless we want a global activity feed.
        messagingTemplate.convertAndSend("/topic/products", 
            new NotificationEvent("PRODUCT_UPDATE", productId, message));
    }

    /**
     * Notify a specific user about their order status change.
     */
    @Transactional
    public void notifyOrderStatusChange(Long userId, Long orderId, String status) {
        sendNotification(userId, "Order Update", "Your order is now " + status, "ORDER_STATUS", "{\"orderId\":" + orderId + "}");
    }

    /**
     * Notify vendor about a new order.
     */
    @Transactional
    public void sendNewOrderNotification(Order order) {
        if (order.getShop() != null && order.getShop().getOwner() != null) {
            sendNotification(
                order.getShop().getOwner().getId(),
                "New Order Received",
                "You have a new order #" + order.getId(),
                "NEW_ORDER",
                "{\"orderId\":" + order.getId() + "}"
            );
        }
    }

    /**
     * Notify admins about system alerts.
     */
    @Transactional
    public void notifyAdmin(String alert) {
        // Save to DB for history
        Notification notification = Notification.builder()
                .recipient(null) // Broadcast to role
                .recipientRole(Role.ADMIN)
                .title("Support System Alert")
                .message(alert)
                .type("SYSTEM_ALERT")
                .createdAt(LocalDateTime.now())
                .isRead(false)
                .build();
        
        Notification saved = notificationRepository.save(notification);
        NotificationDTO dto = convertToDTO(saved);

        // Broadcast to existing real-time topic
        messagingTemplate.convertAndSend("/topic/admin", dto);
    }

    public List<NotificationDTO> getNotificationsForUser(Long userId) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) return java.util.Collections.emptyList();

        // Get personal notifications
        List<Notification> personal = notificationRepository.findByRecipientIdOrderByCreatedAtDesc(userId);
        
        // Get role-based broadcast notifications (where recipient is null)
        List<Notification> broadcasts = notificationRepository.findByRecipientRoleOrderByCreatedAtDesc(user.getRole())
                .stream()
                .filter(n -> n.getRecipient() == null)
                .collect(Collectors.toList());

        // Merge and sort
        List<Notification> all = new java.util.ArrayList<>();
        all.addAll(personal);
        all.addAll(broadcasts);
        all.sort((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()));

        return all.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    public List<NotificationDTO> getNotificationsForUser(Long userId, int page, int size) {
        Page<Notification> paged = notificationRepository.findByRecipientIdOrderByCreatedAtDesc(
                userId, PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100))));
        return paged.getContent().stream().map(this::convertToDTO).collect(Collectors.toList());
    }

    public Map<String, Object> getNotificationsPaged(Long userId, int page, int size) {
        Page<Notification> paged = notificationRepository.findByRecipientIdOrderByCreatedAtDesc(
                userId, PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100))));
        List<NotificationDTO> content = paged.getContent().stream().map(this::convertToDTO).collect(Collectors.toList());
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("content", content);
        res.put("page", paged.getNumber());
        res.put("size", paged.getSize());
        res.put("totalElements", paged.getTotalElements());
        res.put("totalPages", paged.getTotalPages());
        return res;
    }

    @Transactional
    public void markAsRead(Long notificationId) {
        notificationRepository.findById(notificationId).ifPresent(n -> {
            n.setRead(true);
            notificationRepository.save(n);
        });
    }

    @Transactional
    public void markAllAsRead(Long userId) {
        List<Notification> unread = notificationRepository.findByRecipientIdOrderByCreatedAtDesc(userId)
                .stream().filter(n -> !n.isRead()).collect(Collectors.toList());
        unread.forEach(n -> n.setRead(true));
        notificationRepository.saveAll(unread);
    }

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @org.springframework.scheduling.annotation.Async
    public void notifyFollowersOfOffer(Long shopId, String shopName, String productName, Double price, Double mrp) {
        List<Long> followerIds = jdbcTemplate.queryForList(
            "SELECT user_id FROM shop_followers WHERE shop_id = ?",
            Long.class,
            shopId
        );

        if (followerIds == null || followerIds.isEmpty()) return;

        String title = "New Offer from " + shopName + "!";
        String message = productName + " is now available at ₹" + price + " (MRP: ₹" + mrp + "). Save big!";
        String type = "SHOP_OFFER";
        String metadata = "{\"shopId\":" + shopId + "}";

        for (Long userId : followerIds) {
            try {
                sendNotification(userId, title, message, type, metadata);
            } catch (Exception e) {
                // Ignore
            }
        }
    }

    /**
     * Asynchronously notify all followers of a shop when a new product is published and active.
     * Uses paginated follower queries, unique event_id deduplication, STOMP WebSocket, and FCM push.
     */
    @Async
    public void notifyFollowersOfNewProductAsync(Long productId) {
        try {
            Product product = productRepository.findById(productId).orElse(null);
            if (product == null || product.getShop() == null) {
                logger.warn("Skipping new-product notification: product #{} or shop not found", productId);
                return;
            }
            if (product.getStatus() != ProductStatus.PUBLISHED || !Boolean.TRUE.equals(product.getIsActive())) {
                logger.info("Skipping new-product notification: product #{} is not PUBLISHED & active (status={}, active={})",
                        productId, product.getStatus(), product.getIsActive());
                return;
            }

            Shop shop = product.getShop();
            Long shopId = shop.getId();
            String shopName = shop.getName() != null ? shop.getName() : "Shop";
            String productName = product.getName() != null ? product.getName() : "New Product";
            String productImage = product.getImage() != null ? product.getImage() : "";

            String title = "New Product from " + shopName + "!";
            String body = productName + " is now available. Check it out!";
            String type = "NEW_PRODUCT";

            Map<String, Object> metaMap = new LinkedHashMap<>();
            metaMap.put("productId", productId);
            metaMap.put("shopId", shopId);
            metaMap.put("shopName", shopName);
            metaMap.put("productName", productName);
            metaMap.put("productImage", productImage);
            String metadata = objectMapper.writeValueAsString(metaMap);

            Map<String, String> fcmData = new LinkedHashMap<>();
            fcmData.put("productId", String.valueOf(productId));
            fcmData.put("shopId", String.valueOf(shopId));
            fcmData.put("shopName", shopName);
            fcmData.put("productName", productName);
            fcmData.put("productImage", productImage);
            fcmData.put("notificationType", type);
            fcmData.put("clickAction", "/product/" + productId);

            int batchSize = 200;
            int offset = 0;
            int totalNotified = 0;

            while (true) {
                List<Long> followerIds = jdbcTemplate.queryForList(
                        "SELECT user_id FROM shop_followers WHERE shop_id = ? ORDER BY user_id LIMIT ? OFFSET ?",
                        Long.class,
                        shopId, batchSize, offset
                );

                if (followerIds == null || followerIds.isEmpty()) {
                    break;
                }

                List<Long> newlyNotifiedUserIds = new ArrayList<>();

                for (Long userId : followerIds) {
                    String eventId = "NEW_PRODUCT_" + productId + "_USER_" + userId;
                    if (notificationRepository.existsByEventId(eventId)) {
                        continue;
                    }

                    User user = userRepository.findById(userId).orElse(null);
                    if (user == null) continue;

                    try {
                        Notification notification = Notification.builder()
                                .recipient(user)
                                .recipientRole(user.getRole())
                                .shopId(shopId)
                                .productId(productId)
                                .title(title)
                                .message(body)
                                .type(type)
                                .notificationType(type)
                                .eventId(eventId)
                                .metadata(metadata)
                                .createdAt(LocalDateTime.now())
                                .isRead(false)
                                .build();

                        Notification saved = notificationRepository.save(notification);
                        NotificationDTO dto = convertToDTO(saved);

                        messagingTemplate.convertAndSendToUser(
                                userId.toString(),
                                "/queue/notifications",
                                dto
                        );

                        newlyNotifiedUserIds.add(userId);
                        totalNotified++;
                    } catch (Exception ex) {
                        logger.warn("Skipped duplicate or failed notification for user {} on product {}: {}",
                                userId, productId, ex.getMessage());
                    }
                }

                if (!newlyNotifiedUserIds.isEmpty()) {
                    List<String> tokens = deviceTokenRepository.findByUserIdIn(newlyNotifiedUserIds)
                            .stream()
                            .map(UserDeviceToken::getFcmToken)
                            .filter(Objects::nonNull)
                            .distinct()
                            .collect(Collectors.toList());

                    if (!tokens.isEmpty()) {
                        fcmPushService.sendMulticastPush(tokens, title, body, fcmData);
                    }
                }

                if (followerIds.size() < batchSize) {
                    break;
                }
                offset += batchSize;
            }

            logger.info("New-product notification complete for product #{} (shop #{}): notified {} followers",
                    productId, shopId, totalNotified);
        } catch (Exception e) {
            logger.error("Failed new-product notification job for product #{}: {}", productId, e.getMessage(), e);
        }
    }

    private NotificationDTO convertToDTO(Notification n) {
        String shopName = null;
        String productName = null;
        String productImage = null;
        Long shopId = n.getShopId();
        Long productId = n.getProductId();

        if (n.getMetadata() != null && n.getMetadata().trim().startsWith("{")) {
            try {
                JsonNode meta = objectMapper.readTree(n.getMetadata());
                if (shopId == null && meta.hasNonNull("shopId")) shopId = meta.get("shopId").asLong();
                if (productId == null && meta.hasNonNull("productId")) productId = meta.get("productId").asLong();
                if (meta.hasNonNull("shopName")) shopName = meta.get("shopName").asText();
                if (meta.hasNonNull("productName")) productName = meta.get("productName").asText();
                if (meta.hasNonNull("productImage")) productImage = meta.get("productImage").asText();
            } catch (Exception ignored) {
            }
        }

        return NotificationDTO.builder()
                .id(n.getId())
                .title(n.getTitle())
                .message(n.getMessage())
                .type(n.getType())
                .notificationType(n.getNotificationType() != null ? n.getNotificationType() : n.getType())
                .metadata(n.getMetadata())
                .shopId(shopId)
                .shopName(shopName)
                .productId(productId)
                .productName(productName)
                .productImage(productImage)
                .isRead(n.isRead())
                .createdAt(n.getCreatedAt())
                .build();
    }

    @lombok.Data
    @lombok.AllArgsConstructor
    public static class NotificationEvent {
        private String type;
        private Long targetId;
        private String message;
    }
}
