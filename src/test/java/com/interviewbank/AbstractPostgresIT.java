package com.interviewbank;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Base class for integration tests that need PostgreSQL. One container is shared by all test
 * classes in the JVM (started once, stopped by Testcontainers' Ryuk at the end).
 */
public abstract class AbstractPostgresIT {

    @ServiceConnection
    protected static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer(ContainersConfig.POSTGRES_IMAGE);

    static {
        POSTGRES.start();
    }
}
