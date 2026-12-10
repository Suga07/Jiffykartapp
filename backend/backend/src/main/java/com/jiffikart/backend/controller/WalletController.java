package com.jiffikart.backend.controller;

import com.jiffikart.backend.dto.ApiResponse;
import com.jiffikart.backend.entity.Wallet;
import com.jiffikart.backend.service.RazorpayPaymentService;
import com.jiffikart.backend.service.WalletService;
import lombok.Data;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/wallet")
public class WalletController {
    @Autowired
    private WalletService walletService;

    @Autowired
    private RazorpayPaymentService razorpayPaymentService;

    @GetMapping("/{userId}")
    public Wallet getWallet(@PathVariable Long userId) {
        return walletService.getWalletByUserId(userId);
    }

    @PostMapping("/topup/initiate")
    public ResponseEntity<?> initiateTopup(@RequestBody Map<String, Object> body) {
        try {
            Long userId = Long.valueOf(String.valueOf(body.get("userId")));
            Double amount = Double.valueOf(String.valueOf(body.get("amount")));
            return ResponseEntity.ok(razorpayPaymentService.createWalletTopupOrder(userId, amount));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(new ApiResponse(false, e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(new ApiResponse(false, e.getMessage()));
        }
    }

    @PostMapping("/topup/verify")
    public ResponseEntity<?> verifyTopup(@RequestBody Map<String, Object> body) {
        try {
            Long userId = Long.valueOf(String.valueOf(body.get("userId")));
            String razorpayOrderId = String.valueOf(body.get("razorpay_order_id"));
            String razorpayPaymentId = String.valueOf(body.get("razorpay_payment_id"));
            String razorpaySignature = String.valueOf(body.get("razorpay_signature"));
            return ResponseEntity.ok(razorpayPaymentService.verifyWalletTopup(
                    userId, razorpayOrderId, razorpayPaymentId, razorpaySignature));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(new ApiResponse(false, e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(new ApiResponse(false, e.getMessage()));
        }
    }

    @PostMapping("/transaction")
    public ResponseEntity<?> addTransaction(@RequestBody TransactionRequest request) {
        try {
            Wallet updated = walletService.addTransaction(
                    request.getUserId(),
                    request.getAmount(),
                    request.getType(),
                    request.getDescription()
            );
            return ResponseEntity.ok(updated);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(new ApiResponse(false, e.getMessage()));
        }
    }

    @Data
    public static class TransactionRequest {
        private Long userId;
        private Double amount;
        private String type;
        private String description;
    }
}
