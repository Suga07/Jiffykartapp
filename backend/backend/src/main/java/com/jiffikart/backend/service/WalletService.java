package com.jiffikart.backend.service;

import com.jiffikart.backend.entity.Wallet;
import com.jiffikart.backend.entity.Transaction;
import com.jiffikart.backend.repository.WalletRepository;
import com.jiffikart.backend.repository.TransactionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.time.LocalDateTime;

@Service
public class WalletService {
    private static final Logger logger = LoggerFactory.getLogger(WalletService.class);


    @Autowired
    private WalletRepository walletRepository;
    @Autowired
    private TransactionRepository transactionRepository;
    @Autowired
    private com.jiffikart.backend.repository.UserRepository userRepository;

    public Wallet getWalletByUserId(Long userId) {
        if (userId == null) {
            return Wallet.builder().id(0L).balance(0.0).build();
        }
        return walletRepository.findByUserId(userId).orElseGet(() -> {
            com.jiffikart.backend.entity.User user = userRepository.findById(userId).orElse(null);
            if (user == null) {
                logger.warn("Wallet requested for non-existent user id: {}. Returning zero-balance wallet placeholder.", userId);
                return Wallet.builder().id(0L).balance(0.0).build();
            }
            Wallet newWallet = Wallet.builder()
                    .user(user)
                    .balance(0.0)
                    .build();
            return walletRepository.save(newWallet);
        });
    }


    @Transactional
    public Wallet addTransaction(Long userId, Double amount, String type, String description) {
        if (amount == null || amount <= 0) {
            throw new RuntimeException("Amount must be greater than zero.");
        }
        Wallet wallet = getWalletByUserId(userId);
        double currentBalance = wallet.getBalance() != null ? wallet.getBalance() : 0.0;

        if ("debit".equalsIgnoreCase(type)) {
            if (currentBalance < amount) {
                throw new RuntimeException("Insufficient Jiffy Wallet balance.");
            }
            wallet.setBalance(currentBalance - amount);
        } else {
            wallet.setBalance(currentBalance + amount);
        }

        Transaction t = Transaction.builder()
                .wallet(wallet)
                .amount(amount)
                .type(type != null ? type.toLowerCase() : "credit")
                .description(description)
                .date(LocalDateTime.now())
                .status("completed")
                .build();

        Transaction savedTx = transactionRepository.save(t);
        if (wallet.getTransactions() == null) {
            wallet.setTransactions(new java.util.ArrayList<>());
        }
        wallet.getTransactions().add(0, savedTx);
        return walletRepository.save(wallet);
    }
}
