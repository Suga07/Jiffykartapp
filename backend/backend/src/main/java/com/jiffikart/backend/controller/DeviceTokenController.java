package com.jiffikart.backend.controller;

import com.jiffikart.backend.dto.ApiResponse;
import com.jiffikart.backend.entity.User;
import com.jiffikart.backend.entity.UserDeviceToken;
import com.jiffikart.backend.repository.UserDeviceTokenRepository;
import com.jiffikart.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;

@RestController
@RequestMapping("/api/customer/device-tokens")
public class DeviceTokenController {

    @Autowired
    private UserDeviceTokenRepository deviceTokenRepository;

    @Autowired
    private UserRepository userRepository;

    private User getAuthenticatedUser(Authentication authentication) {
        String identifier = authentication.getName();
        try {
            Long userId = Long.parseLong(identifier);
            return userRepository.findById(userId)
                    .or(() -> userRepository.findFirstByPhoneOrderByIdAsc(identifier))
                    .or(() -> userRepository.findByEmailIgnoreCase(identifier))
                    .orElseThrow(() -> new RuntimeException("User not found"));
        } catch (NumberFormatException e) {
            return userRepository.findFirstByPhoneOrderByIdAsc(identifier)
                    .or(() -> userRepository.findByEmailIgnoreCase(identifier))
                    .orElseThrow(() -> new RuntimeException("User not found"));
        }
    }

    @PostMapping
    @Transactional
    public ResponseEntity<?> registerToken(@RequestBody Map<String, String> body, Authentication authentication) {
        try {
            User user = getAuthenticatedUser(authentication);
            String fcmToken = body.get("fcmToken");
            String deviceType = body.getOrDefault("deviceType", "WEB").toUpperCase();

            if (fcmToken == null || fcmToken.isBlank()) {
                return ResponseEntity.badRequest().body(new ApiResponse(false, "fcmToken is required"));
            }

            UserDeviceToken tokenEntity = deviceTokenRepository.findByFcmToken(fcmToken.trim())
                    .orElseGet(() -> UserDeviceToken.builder().fcmToken(fcmToken.trim()).build());

            tokenEntity.setUserId(user.getId());
            tokenEntity.setDeviceType(deviceType);
            tokenEntity.setUpdatedAt(LocalDateTime.now());
            deviceTokenRepository.save(tokenEntity);

            return ResponseEntity.ok(Map.of("success", true, "message", "Device token registered"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(new ApiResponse(false, e.getMessage()));
        }
    }

    @DeleteMapping
    @Transactional
    public ResponseEntity<?> removeToken(@RequestBody Map<String, String> body, Authentication authentication) {
        try {
            getAuthenticatedUser(authentication);
            String fcmToken = body.get("fcmToken");
            if (fcmToken != null && !fcmToken.isBlank()) {
                deviceTokenRepository.deleteByFcmToken(fcmToken.trim());
            }
            return ResponseEntity.ok(Map.of("success", true, "message", "Device token removed"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(new ApiResponse(false, e.getMessage()));
        }
    }
}
