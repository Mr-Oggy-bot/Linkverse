package com.linkverse.security;

import com.linkverse.repositories.SessionRepository;
import com.linkverse.utilities.Hashes;

import jakarta.servlet.*;
import jakarta.servlet.http.*;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

@Component
public class SessionFilter extends OncePerRequestFilter {
    private final SessionRepository sessions;

    public SessionFilter(SessionRepository sessions) {
        this.sessions = sessions;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ") && header.length() < 512) {
            sessions.findById(Hashes.sha256(header.substring(7)))
                    .filter(s -> s.getExpiresAt().isAfter(Instant.now()))
                    .ifPresent(
                            s ->
                                    SecurityContextHolder.getContext()
                                            .setAuthentication(
                                                    new UsernamePasswordAuthenticationToken(
                                                            s.getUserId(), null, List.of())));
        }
        chain.doFilter(request, response);
    }
}
