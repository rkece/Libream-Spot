package com.spot.config;

import com.spot.model.Role;
import com.spot.model.User;
import com.spot.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Optionally seeds a local default user on startup for seamless desktop usage.
 * Does NOT seed any mock projects, scans, or findings.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final SpotProperties spotProperties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        if (!spotProperties.getSecurity().isSeedDefaultUser()) {
            return;
        }
        String email = spotProperties.getSecurity().getDefaultUserEmail();
        var existing = userRepository.findByEmailIgnoreCase(email);
        if (existing.isPresent()) {
            // Backfill userCode for databases created before userCode was introduced
            User u = existing.get();
            if (u.getUserCode() == null || u.getUserCode().isBlank()) {
                u.setUserCode("SP_01");
                userRepository.save(u);
                log.info("Backfilled userCode SP_01 for existing user: {}", email);
            }
            return;
        }
        long nextNum = userRepository.count() + 1;
        User user = User.builder()
                .userCode(String.format("SP_%02d", nextNum))
                .email(email)
                .displayName("Spot Local Developer")
                .passwordHash(passwordEncoder.encode(spotProperties.getSecurity().getDefaultUserPassword()))
                .role(Role.ADMIN)
                .localDefault(true)
                .build();
        userRepository.save(user);
        log.info("Seeded local default user: {} ({})", email, user.getUserCode());
    }
}
