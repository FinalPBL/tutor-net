package com.tutornet.socialcontent.platform.resilience;

import java.util.function.Function;
import java.util.function.Supplier;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.stereotype.Component;

@Component
public class CircuitBreakerExecutor {
    private final CircuitBreakerFactory<?, ?> factory;

    public CircuitBreakerExecutor(CircuitBreakerFactory<?, ?> factory) {
        this.factory = factory;
    }

    public <T> T run(String name, Supplier<T> action, Function<Throwable, T> fallback) {
        return factory.create(name).run(action, fallback);
    }
}
