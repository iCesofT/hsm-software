package io.github.icesoft.hsm;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.containers.wait.strategy.WaitAllStrategy;
import org.testcontainers.postgresql.PostgreSQLContainer;

interface SharedPostgres {

    @ServiceConnection
    PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine")
            .waitingFor(new WaitAllStrategy()
                    .withStrategy(Wait.forLogMessage(".*ready to accept connections.*\\s", 2))
                    .withStrategy(Wait.forListeningPort()));
}
