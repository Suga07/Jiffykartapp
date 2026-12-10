package com.jiffikart.backend.security;

import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import jakarta.servlet.http.HttpServletResponse;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class WebSecurityConfig {
    @Autowired
    private AuthTokenFilter authTokenFilter;

    // @org.springframework.beans.factory.annotation.Value("${jiffikart.cors.allowed-origins:http://localhost:3000,http://localhost:3001,http://localhost:3002,http://localhost:3003,http://localhost:3004,http://localhost:3005,http://localhost:5173,http://localhost:5174,http://localhost:5175,https://d16doz46x583qo.cloudfront.net,https://d8mbqkxyxb6oo.cloudfront.net,https://d1bluvlr9vpwsp.cloudfront.net}")
    // private String allowedOrigins;

    @org.springframework.beans.factory.annotation.Value(
            "${jiffikart.cors.allowed-origins:" +
            "http://localhost:3000," +
            "http://localhost:3001," +
            "http://localhost:3002," +
            "http://localhost:3003," +
            "http://localhost:3004," +
            "http://localhost:3005," +
            "http://localhost:5173," +
            "http://localhost:5174," +
            "http://localhost:5175," +
            "https://jiffykart.in," +
            "https://admin.jiffykart.in," +
            "https://vendor.jiffykart.in," +
            "https://api.jiffykart.in," +
            "https://d16doz46x583qo.cloudfront.net," +
            "https://d8mbqkxyxb6oo.cloudfront.net," +
            "https://d1bluvlr9vpwsp.cloudfront.net}")
            
        private String allowedOrigins;


    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers("/api/razorpay/payment/**").permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers("/actuator/**").permitAll()
                        .requestMatchers("/api/public/**").permitAll()
                        .requestMatchers("/api/notifications/**").permitAll()
                         .requestMatchers("/ws").permitAll()
                        .requestMatchers("/ws/**").permitAll()
                        .requestMatchers("/api/shops", "/api/shops/**").permitAll()
                        .requestMatchers("/api/banners", "/api/banners/**").permitAll()
                        .requestMatchers("/api/customer/shops/*/follow", "/api/customer/shops/*/unfollow", "/api/customer/shops/followed").hasRole("CUSTOMER")
                        .requestMatchers("/api/customer/shops/**").permitAll()
                        .requestMatchers("/api/customer/products", "/api/customer/products/**").permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/customer/reviews/**").permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/subscriptions/plans").permitAll()
                        .requestMatchers("/api/customer/**").hasRole("CUSTOMER")
                        .requestMatchers("/api/vendor/**").hasRole("VENDOR")
                        .requestMatchers("/api/admin/debug/**").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers("/uploads/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        // Table discovery endpoints (read-only, no auth needed for browsing)
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/bookings/tables/**").permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/bookings/available").permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/bookings/shop/**").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            response.setContentType("application/json");
                            response.getWriter().write("{\"success\": false, \"message\": \"Unauthorized: "
                                    + authException.getMessage() + "\"}");
                        })
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            response.setContentType("application/json");
                            response.getWriter().write("{\"success\": false, \"message\": \"Access Denied: "
                                    + accessDeniedException.getMessage() + "\"}");
                        }));

        http.addFilterBefore(authTokenFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public UrlBasedCorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        if (allowedOrigins != null && !allowedOrigins.trim().isEmpty()) {
            List<String> origins = Arrays.stream(allowedOrigins.split(","))
                    .map(String::trim)
                    .filter(origin -> !origin.isEmpty())
                    .toList();
            configuration.setAllowedOriginPatterns(origins);
        } else {
            configuration.setAllowedOriginPatterns(Arrays.asList("*"));
        }
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        configuration.setAllowedHeaders(Arrays.asList("*"));
        configuration.setExposedHeaders(Arrays.asList("Authorization"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
