package com.linkverse.repositories;

import com.linkverse.entities.Link;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.*;

public interface LinkRepository extends JpaRepository<Link, UUID>, JpaSpecificationExecutor<Link> {
    Optional<Link> findByCode(String code);

    boolean existsByCode(String code);

    @Query(value = "SELECT nextval('short_code_seq')", nativeQuery = true)
    long nextSequence();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Link l where l.id=:id and l.ownerId=:owner")
    Optional<Link> lockOwned(@Param("id") UUID id, @Param("owner") UUID owner);

    // PostgreSQL row lock serializes consumption and edits without loading destination/tag data on
    // a cache hit.
    @Query(
            value =
                    "SELECT id AS id, owner_id AS ownerId, version AS version, active AS active, one_time AS oneTime, consumed_at AS consumedAt, expires_at AS expiresAt, password_hash AS passwordHash FROM links WHERE code=:code FOR UPDATE",
            nativeQuery = true)
    Optional<Gate> lockGate(@Param("code") String code);

    interface Gate {
        UUID getId();

        UUID getOwnerId();

        long getVersion();

        boolean getActive();

        boolean getOneTime();

        Instant getConsumedAt();

        Instant getExpiresAt();

        String getPasswordHash();
    }

    @Query(
            "select count(l) from Link l where l.ownerId=:owner and (:demo is null or l.synthetic=:demo)")
    long countLinks(@Param("owner") UUID owner, @Param("demo") Boolean demo);

    @Query(
            "select count(l) from Link l where l.ownerId=:owner and (:demo is null or l.synthetic=:demo) and l.active=true and l.consumedAt is null and (l.expiresAt is null or l.expiresAt>:now)")
    long countActive(
            @Param("owner") UUID owner, @Param("demo") Boolean demo, @Param("now") Instant now);

    @Query(
            "select count(l) from Link l where l.ownerId=:owner and (:demo is null or l.synthetic=:demo) and l.expiresAt<=:now")
    long countExpired(
            @Param("owner") UUID owner, @Param("demo") Boolean demo, @Param("now") Instant now);

    List<Link> findByOwnerIdAndSyntheticTrue(UUID owner);
}
