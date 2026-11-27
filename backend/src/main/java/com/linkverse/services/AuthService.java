package com.linkverse.services;

import com.linkverse.dto.Api.*;
import com.linkverse.entities.*;
import com.linkverse.exceptions.ApiException;
import com.linkverse.repositories.*;
import com.linkverse.utilities.Hashes;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.*;
import java.util.*;

@Service
public class AuthService {
    private final UserRepository users;
    private final SessionRepository sessions;
    private final PasswordEncoder encoder;
    private final SecureRandom random = new SecureRandom();
    private final long hours;
    private final String dummyHash;

    public AuthService(
            UserRepository users,
            SessionRepository sessions,
            PasswordEncoder encoder,
            @Value("${app.session-hours}") long hours) {
        this.users = users;
        this.sessions = sessions;
        this.encoder = encoder;
        this.hours = hours;
        dummyHash = encoder.encode("timing-equalization-password");
    }

    @Transactional
    public Auth register(Register input) {
        checkPasswordBytes(input.password());
        String email = input.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmail(email))
            throw new ApiException(
                    HttpStatus.CONFLICT, "EMAIL_EXISTS", "Email is already registered");
        return issue(
                users.save(
                        new AppUser(
                                email,
                                encoder.encode(input.password()),
                                input.displayName().trim())));
    }

    @Transactional
    public Auth login(Login input) {
        checkPasswordBytes(input.password());
        AppUser user =
                users.findByEmail(input.email().trim().toLowerCase(Locale.ROOT)).orElse(null);
        boolean valid =
                encoder.matches(
                        input.password(), user == null ? dummyHash : user.getPasswordHash());
        if (!valid || user == null)
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password");
        sessions.deleteExpired(Instant.now());
        return issue(user);
    }

    private Auth issue(AppUser user) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expiry = Instant.now().plus(Duration.ofHours(hours));
        sessions.save(new AuthSession(Hashes.sha256(token), user.getId(), expiry));
        return new Auth(token, "Bearer", expiry, Profile.from(user));
    }

    @Transactional
    public void logout(String authorization) {
        sessions.deleteById(Hashes.sha256(authorization.substring(7)));
    }

    @Transactional(readOnly = true)
    public Profile profile(UUID owner) {
        return Profile.from(users.findById(owner).orElseThrow(ApiException::missing));
    }

    @Transactional
    public Profile update(UUID owner, ProfileUpdate input) {
        try {
            ZoneId.of(input.timezone());
        } catch (DateTimeException e) {
            throw ApiException.bad("Unknown IANA timezone");
        }
        AppUser user = users.findById(owner).orElseThrow(ApiException::missing);
        user.updateProfile(input.displayName().trim(), input.timezone());
        return Profile.from(user);
    }

    public static void checkPasswordBytes(String password) {
        if (password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
            throw ApiException.bad("Password must fit within 72 UTF-8 bytes");
    }
}
