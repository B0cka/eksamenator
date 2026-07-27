package db;

import com.redis.testcontainers.RedisContainer;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
public class RedisContainerHolder {

    @Container
    @ServiceConnection(name = "redis")
    static RedisContainer redis = new RedisContainer("redis:alpine")
            .withExposedPorts(6379);
}