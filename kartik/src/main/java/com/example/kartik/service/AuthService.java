package com.example.kartik.service;

import com.example.kartik.dto.*;
import com.example.kartik.model.User;
import com.example.kartik.repo.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    @Value("${google.client-id:}")
    private String googleClientId;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${resend.api-key:}")
    private String resendApiKey;

    @Value("${resend.from:LinkPulse <onboarding@resend.dev>}")
    private String resendFrom;

    @Value("${brevo.api-key:}")
    private String brevoApiKey;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new RuntimeException("Email is already in use!");
        }

        User user = new User();
        user.setEmail(request.email());
        user.setPassword(passwordEncoder.encode(request.password()));
        userRepository.save(user);

        String token = jwtService.generateToken(user.getEmail());
        return new AuthResponse(token, "User registered successfully");
    }

    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new RuntimeException("Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new RuntimeException("Invalid email or password");
        }

        String token = jwtService.generateToken(user.getEmail());
        return new AuthResponse(token, "Login successful");
    }

    public AuthResponse googleLogin(GoogleLoginRequest request) {
        if (googleClientId == null || googleClientId.isBlank()) {
            throw new RuntimeException("Google Sign-In is not configured on the server.");
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> tokenInfo = RestClient.create()
                .get()
                .uri("https://oauth2.googleapis.com/tokeninfo?id_token={token}", request.credential())
                .retrieve()
                .body(Map.class);

        if (tokenInfo == null) {
            throw new RuntimeException("Invalid Google token.");
        }

        String aud = String.valueOf(tokenInfo.getOrDefault("aud", ""));
        String email = String.valueOf(tokenInfo.getOrDefault("email", ""));
        String emailVerified = String.valueOf(tokenInfo.getOrDefault("email_verified", "false"));

        if (!googleClientId.equals(aud) || email.isBlank() || !"true".equalsIgnoreCase(emailVerified)) {
            throw new RuntimeException("Google token verification failed.");
        }

        User user = userRepository.findByEmail(email).orElseGet(() -> {
            User newUser = new User();
            newUser.setEmail(email);
            newUser.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
            return userRepository.save(newUser);
        });

        String token = jwtService.generateToken(user.getEmail());
        return new AuthResponse(token, "Google sign-in successful");
    }

    public String getGoogleClientId() {
        return googleClientId == null ? "" : googleClientId;
    }

    public void forgotPassword(ForgotPasswordRequest request) {
        boolean hasBrevo = brevoApiKey != null && !brevoApiKey.isBlank() && mailUsername != null && !mailUsername.isBlank();
        boolean hasResend = resendApiKey != null && !resendApiKey.isBlank();
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        boolean hasSmtp = mailSender != null && mailUsername != null && !mailUsername.isBlank();

        if (!hasBrevo && !hasResend && !hasSmtp) {
            throw new RuntimeException("Email service is not configured yet.");
        }

        userRepository.findByEmail(request.email()).ifPresent(user -> {
            String otp = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
            user.setResetOtp(otp);
            user.setResetOtpExpiresAt(LocalDateTime.now().plusMinutes(10));
            userRepository.save(user);

            String subject = "LinkPulse Password Reset Code";
            String body = "Your LinkPulse password reset code is: " + otp + "\n\nThis code expires in 10 minutes.";

            if (hasBrevo) {
                RestClient.create()
                        .post()
                        .uri("https://api.brevo.com/v3/smtp/email")
                        .header("api-key", brevoApiKey)
                        .header("Content-Type", "application/json")
                        .body(Map.of(
                                "sender", Map.of("name", "LinkPulse", "email", mailUsername),
                                "to", new Object[]{Map.of("email", user.getEmail())},
                                "subject", subject,
                                "textContent", body
                        ))
                        .retrieve()
                        .toBodilessEntity();
            } else if (hasResend) {
                RestClient.create()
                        .post()
                        .uri("https://api.resend.com/emails")
                        .header("Authorization", "Bearer " + resendApiKey)
                        .header("Content-Type", "application/json")
                        .body(Map.of(
                                "from", resendFrom,
                                "to", new String[]{user.getEmail()},
                                "subject", subject,
                                "text", body
                        ))
                        .retrieve()
                        .toBodilessEntity();
            } else {
                SimpleMailMessage message = new SimpleMailMessage();
                message.setFrom(mailUsername);
                message.setTo(user.getEmail());
                message.setSubject(subject);
                message.setText(body);
                mailSender.send(message);
            }
        });
    }

    public void resetPassword(ResetPasswordRequest request) {
        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new RuntimeException("Invalid email or reset code."));

        if (user.getResetOtp() == null || user.getResetOtpExpiresAt() == null
                || user.getResetOtpExpiresAt().isBefore(LocalDateTime.now())
                || !user.getResetOtp().equals(request.otp().trim())) {
            throw new RuntimeException("Invalid or expired reset code.");
        }

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        user.setResetOtp(null);
        user.setResetOtpExpiresAt(null);
        userRepository.save(user);
    }
}
