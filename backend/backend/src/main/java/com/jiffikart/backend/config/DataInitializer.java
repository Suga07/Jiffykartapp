package com.jiffikart.backend.config;

import com.jiffikart.backend.entity.*;
import com.jiffikart.backend.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;

@Component
public class DataInitializer implements CommandLineRunner {
        @Autowired
        private ShopRepository shopRepository;
        @Autowired
        private ProductRepository productRepository;
        @Autowired
        private BannerRepository bannerRepository;
        @Autowired
        private UserRepository userRepository;
        @Autowired
        private CategoryRepository categoryRepository;
        @Autowired
        private PasswordEncoder passwordEncoder;

        @Value("${admin.email}")
        private String adminEmail;

        @Value("${admin.password}")
        private String adminPassword;


        @Override
        public void run(String... args) {
                // String adminEmail = System.getenv("ADMIN_EMAIL") != null ? System.getenv("ADMIN_EMAIL") : "admin@jiffykart.org";
                // String adminPassword = System.getenv("ADMIN_PASSWORD");
                // if (adminPassword == null || adminPassword.isBlank()) {
                //         throw new IllegalStateException("ADMIN_PASSWORD environment variable is not set");
                // }

                // Seed admin user or update if exists
                userRepository.findByEmailIgnoreCase(adminEmail).ifPresentOrElse(admin -> {
                        admin.setPassword(passwordEncoder.encode(adminPassword));
                        admin.setEnabled(true);
                        admin.setEmailVerified(true);
                        admin.setRole(Role.ADMIN);
                        userRepository.save(admin);
                        System.out.println("✅ Admin user veri fied: " + adminEmail);
                }, () -> {
                        userRepository.findByPhone("0000000000").ifPresentOrElse(existingUser -> {
                                existingUser.setEmail(adminEmail);
                                existingUser.setPassword(passwordEncoder.encode(adminPassword));
                                existingUser.setRole(Role.ADMIN);
                                existingUser.setEnabled(true);
                                existingUser.setEmailVerified(true);
                                existingUser.setPhoneVerified(true);
                                userRepository.save(existingUser);
                                System.out.println("✅ Existing user updated to admin: " + adminEmail);
                        }, () -> {
                                User admin = User.builder()
                                                .name("JiffyKart Admin")
                                                .email(adminEmail)
                                                .phone("0000000000")
                                                .password(passwordEncoder.encode(adminPassword))
                                                .role(Role.ADMIN)
                                                .enabled(true)
                                                .emailVerified(true)
                                                .phoneVerified(true)
                                                .build();
                                userRepository.save(admin);
                                System.out.println("✅ Admin user seeded: " + adminEmail);
                        });
                });

                // Seed Furniture category if not exists
                if (categoryRepository.findByName("Furniture").isEmpty()) {
                        Category furniture = Category.builder()
                                        .name("Furniture")
                                        .subCategories(Arrays.asList("Beds", "Sofas", "Tables", "Chairs", "Storage"))
                                        .isActive(true)
                                        .build();
                        categoryRepository.save(furniture);
                        System.out.println("✅ Furniture category seeded");
                }
        }
}
