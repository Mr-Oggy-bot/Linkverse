package com.linkverse;

import org.testcontainers.containers.*;
import org.testcontainers.utility.DockerImageName;

/** Disposable real services isolated from Compose development data. */
public final class DockerTestInfrastructure implements AutoCloseable {
    public final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"));
    public final GenericContainer<?> redis =
            new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine"))
                    .withExposedPorts(6379);

    public DockerTestInfrastructure() {
        postgres.start();
        try {
            redis.start();
        } catch (RuntimeException e) {
            postgres.stop();
            throw e;
        }
    }

    public void stopRedis() {
        redis.getDockerClient().stopContainerCmd(redis.getContainerId()).withTimeout(1).exec();
    }

    public void startRedis() {
        redis.getDockerClient().startContainerCmd(redis.getContainerId()).exec();
    }

    @Override
    public void close() {
        redis.stop();
        postgres.stop();
    }
}
