package com.spot.service;

import com.spot.config.SpotProperties;
import com.spot.dto.AuthDtos;
import com.spot.exception.ConflictException;
import com.spot.model.Role;
import com.spot.model.User;
import com.spot.repository.UserRepository;
import com.spot.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final SpotProperties spotProperties;

    @Transactional
    public AuthDtos.AuthResponse register(AuthDtos.RegisterRequest req) {
        if (userRepository.existsByEmailIgnoreCase(req.email())) {
            throw new ConflictException("An account with that email already exists");
        }
        long nextNum = userRepository.count() + 1;
        String userCode = String.format("SP_%02d", nextNum);
        User user = User.builder()
                .userCode(userCode)
                .email(req.email().trim().toLowerCase())
                .displayName(req.displayName().trim())
                .passwordHash(passwordEncoder.encode(req.password()))
                .role(Role.USER)
                .localDefault(false)
                .build();
        user = userRepository.save(user);
        return toAuthResponse(user);
    }

    @Transactional(readOnly = true)
    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest req) {
        User user = userRepository.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));
        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid credentials");
        }
        return toAuthResponse(user);
    }

    private AuthDtos.AuthResponse toAuthResponse(User user) {
        String token = jwtService.generateToken(user);
        return new AuthDtos.AuthResponse(
                token,
                "Bearer",
                spotProperties.getSecurity().getJwtExpirationMs(),
                new AuthDtos.UserDto(
                        user.getId(),
                        user.getUserCode(),
                        user.getEmail(),
                        user.getDisplayName(),
                        user.getRole().name(),
                        user.isLocalDefault()
                )
        );
    }
}
