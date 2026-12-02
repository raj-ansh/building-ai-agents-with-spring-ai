package com.rajkumarpanda.agents.chat.reliable;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.ConcurrencyLimit;
import org.springframework.resilience.annotation.EnableResilientMethods;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class ConcurrencyLimitFluxTest {

    /** The limit holds while the method runs: for a Flux, only assembly. */
    @Test
    void aLimitOnAMethodThatReturnsAFluxLimitsNothing() {
        try (var context = new AnnotationConfigApplicationContext(
                Slow.class)) {
            Slow slow = context.getBean(Slow.class);
            long start = System.nanoTime();

            List<String> all = Flux.merge(slow.stream(), slow.stream(),
                    slow.stream()).collectList().block();

            assertThat(all).hasSize(3);
            assertThat(Duration.ofNanos(System.nanoTime() - start))
                    .isLessThan(Duration.ofMillis(900));
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableResilientMethods
    static class Slow {
        @ConcurrencyLimit(value = 1,
                policy = ConcurrencyLimit.ThrottlePolicy.REJECT)
        public Flux<String> stream() {
            return Mono.delay(Duration.ofMillis(500)).thenReturn("x").flux();
        }
    }
}
