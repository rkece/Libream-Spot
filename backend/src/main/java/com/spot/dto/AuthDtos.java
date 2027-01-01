package com.spot.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {}

    public record RegisterRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(min = 2, max = 120) String displayName,
            @NotBlank @Size(min = 8, max = 128) String password
    ) {}

    public record AuthResponse(
            String token,
            String tokenType,
            long expiresInMs,
            UserDto user
    ) {}

    public record UserDto(
            UUID id,
            String userCode,
            String email,
            String displayName,
            String role,
            boolean localDefault
    ) {}
}
