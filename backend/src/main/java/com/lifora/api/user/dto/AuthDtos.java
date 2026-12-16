package com.lifora.api.user.dto;

import com.lifora.api.user.User;
import com.lifora.api.user.UserPreference;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public class AuthDtos {
    public record RegisterRequest(
            @NotBlank @Email @Size(max = 190) String email,
            @NotBlank @Size(min = 8, max = 100) String password,
            @NotBlank @Size(max = 120) String fullName) {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password) {}

    public record UserView(Long id, String email, String fullName, String role, Instant createdAt) {
        public static UserView from(User user) {
            return new UserView(user.getId(), user.getEmail(), user.getFullName(), user.getRole(), user.getCreatedAt());
        }
    }

    public record AuthResponse(String token, UserView user, UserPreference preferences) {}

    public record MeResponse(UserView user, UserPreference preferences) {}

    public record UpdateProfileRequest(@NotBlank @Size(max = 120) String fullName) {}

    public record ChangePasswordRequest(@NotBlank String currentPassword,
                                        @NotBlank @Size(min = 8, max = 100) String newPassword) {}

    public record DeleteAccountRequest(@NotBlank String password, @NotBlank String confirmation) {}
}
