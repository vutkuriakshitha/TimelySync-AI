package com.timelysync.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.timelysync.model.User;
import com.timelysync.payload.request.ChangePasswordRequest;
import com.timelysync.payload.response.ForgotPasswordResponse;
import com.timelysync.repository.AchievementRepository;
import com.timelysync.repository.NotificationRepository;
import com.timelysync.repository.PredictionHistoryRepository;
import com.timelysync.repository.TaskRepository;
import com.timelysync.repository.UserRepository;
import com.timelysync.security.jwt.JwtUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtUtils jwtUtils;
    @Mock private EmailService emailService;
    @Mock private TaskRepository taskRepository;
    @Mock private NotificationRepository notificationRepository;
    @Mock private AchievementRepository achievementRepository;
    @Mock private PredictionHistoryRepository predictionHistoryRepository;
    @Mock private FileStorageService fileStorageService;

    @InjectMocks private AuthService authService;

    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId("u1");
        user.setEmail("student@example.com");
        user.setPassword("hashed-old");
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(user));
        when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());
        when(emailService.buildPasswordResetLink(anyString())).thenReturn("http://app/reset-password?token=abc");
        when(emailService.isMailConfigured()).thenReturn(false);
    }

    @Test
    void resetLinkIsNeverReturnedWhenFallbackIsOff() {
        ReflectionTestUtils.setField(authService, "allowInAppResetFallback", false);

        ForgotPasswordResponse existing = authService.requestPasswordReset("student@example.com");
        ForgotPasswordResponse missing = authService.requestPasswordReset("nobody@example.com");

        assertNull(existing.getResetLink());
        // Same answer whether or not the account exists (no account discovery).
        assertEquals(missing.getMessage(), existing.getMessage());
        assertEquals(missing.isEmailDelivered(), existing.isEmailDelivered());
        assertNull(user.getPasswordResetTokenHash()); // unused token is cleared
    }

    @Test
    void resetLinkIsReturnedOnlyWithLocalFallbackOn() {
        ReflectionTestUtils.setField(authService, "allowInAppResetFallback", true);
        ForgotPasswordResponse response = authService.requestPasswordReset("student@example.com");
        assertEquals("http://app/reset-password?token=abc", response.getResetLink());
    }

    @Test
    void changingPasswordInvalidatesOldTokens() {
        ChangePasswordRequest request = new ChangePasswordRequest();
        request.setCurrentPassword("old-password");
        request.setNewPassword("new-password-123");
        when(passwordEncoder.matches("old-password", "hashed-old")).thenReturn(true);
        when(passwordEncoder.encode("new-password-123")).thenReturn("hashed-new");
        when(jwtUtils.generateToken(any(User.class))).thenReturn("fresh-token");

        String token = authService.changePassword(user, request);

        assertEquals(1, user.getTokenVersionOrZero());
        assertEquals("hashed-new", user.getPassword());
        assertEquals("fresh-token", token);
    }

    @Test
    void deletingAccountDeletesAllOfTheUsersData() {
        when(taskRepository.findByUserId("u1")).thenReturn(java.util.List.of());
        authService.deleteAccount(user);
        verify(taskRepository).deleteByUserId("u1");
        verify(notificationRepository).deleteByUserId("u1");
        verify(achievementRepository).deleteByUserId("u1");
        verify(predictionHistoryRepository).deleteByUserId("u1");
        verify(userRepository).delete(user);
    }
}
