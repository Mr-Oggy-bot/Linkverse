package com.linkverse.repositories;

import com.linkverse.entities.AuthSession;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SessionRepository extends JpaRepository<AuthSession, String> {
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(
            "delete from AuthSession s where s.expiresAt < :now")
    void deleteExpired(
            @org.springframework.data.repository.query.Param("now") java.time.Instant now);
}
