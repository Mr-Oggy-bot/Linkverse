package com.linkverse.repositories;

import com.linkverse.entities.Click;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.*;

public interface ClickRepository extends JpaRepository<Click, UUID> {
    @Query(
            value =
                    "SELECT count(*) AS total, coalesce(avg(c.latency_nanos)/1000000.0,0) AS latency, coalesce(avg(CASE WHEN c.cache_hit THEN 1.0 ELSE 0.0 END),0) AS hitRatio FROM clicks c JOIN links l ON l.id=c.link_id WHERE l.owner_id=:owner AND (CAST(:link AS uuid) IS NULL OR c.link_id=:link) AND (CAST(:demo AS boolean) IS NULL OR c.synthetic=:demo)",
            nativeQuery = true)
    Summary summary(
            @Param("owner") UUID owner, @Param("link") UUID link, @Param("demo") Boolean demo);

    interface Summary {
        long getTotal();

        double getLatency();

        double getHitRatio();
    }

    @Query(
            value =
                    "SELECT to_char(c.clicked_at AT TIME ZONE 'UTC','YYYY-MM-DD') AS label,count(*) AS value FROM clicks c JOIN links l ON l.id=c.link_id WHERE l.owner_id=:owner AND (CAST(:link AS uuid) IS NULL OR c.link_id=:link) AND (CAST(:demo AS boolean) IS NULL OR c.synthetic=:demo) GROUP BY label ORDER BY label",
            nativeQuery = true)
    List<Bucket> timeline(
            @Param("owner") UUID owner, @Param("link") UUID link, @Param("demo") Boolean demo);

    @Query(
            value =
                    "SELECT c.device AS label,count(*) AS value FROM clicks c JOIN links l ON l.id=c.link_id WHERE l.owner_id=:owner AND (CAST(:link AS uuid) IS NULL OR c.link_id=:link) AND (CAST(:demo AS boolean) IS NULL OR c.synthetic=:demo) GROUP BY c.device",
            nativeQuery = true)
    List<Bucket> devices(
            @Param("owner") UUID owner, @Param("link") UUID link, @Param("demo") Boolean demo);

    @Query(
            value =
                    "SELECT c.browser AS label,count(*) AS value FROM clicks c JOIN links l ON l.id=c.link_id WHERE l.owner_id=:owner AND (CAST(:link AS uuid) IS NULL OR c.link_id=:link) AND (CAST(:demo AS boolean) IS NULL OR c.synthetic=:demo) GROUP BY c.browser",
            nativeQuery = true)
    List<Bucket> browsers(
            @Param("owner") UUID owner, @Param("link") UUID link, @Param("demo") Boolean demo);

    @Query(
            value =
                    "SELECT c.referrer AS label,count(*) AS value FROM clicks c JOIN links l ON l.id=c.link_id WHERE l.owner_id=:owner AND (CAST(:link AS uuid) IS NULL OR c.link_id=:link) AND (CAST(:demo AS boolean) IS NULL OR c.synthetic=:demo) GROUP BY c.referrer",
            nativeQuery = true)
    List<Bucket> referrers(
            @Param("owner") UUID owner, @Param("link") UUID link, @Param("demo") Boolean demo);

    @Query(
            value =
                    "SELECT c.country AS label,count(*) AS value FROM clicks c JOIN links l ON l.id=c.link_id WHERE l.owner_id=:owner AND (CAST(:link AS uuid) IS NULL OR c.link_id=:link) AND (CAST(:demo AS boolean) IS NULL OR c.synthetic=:demo) GROUP BY c.country",
            nativeQuery = true)
    List<Bucket> countries(
            @Param("owner") UUID owner, @Param("link") UUID link, @Param("demo") Boolean demo);

    @Query(
            value =
                    "SELECT l.code AS label,count(*) AS value FROM clicks c JOIN links l ON l.id=c.link_id WHERE l.owner_id=:owner AND (CAST(:demo AS boolean) IS NULL OR c.synthetic=:demo) GROUP BY l.code ORDER BY value DESC LIMIT 10",
            nativeQuery = true)
    List<Bucket> popular(@Param("owner") UUID owner, @Param("demo") Boolean demo);

    interface Bucket {
        String getLabel();

        long getValue();
    }

    long countByLinkId(UUID id);
}
