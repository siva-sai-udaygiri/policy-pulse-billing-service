package com.policypulse.billing.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Collections;
import java.util.Optional;
import java.util.UUID;

@Service
public class PaymentReconciliationLockService {

    private static final String LOCK_KEY =
            "billing:payment-reconciliation:lock";

    private static final DefaultRedisScript<Long> RELEASE_SCRIPT =
            new DefaultRedisScript<>(
                    """
                    if redis.call('get', KEYS[1]) == ARGV[1] then
                        return redis.call('del', KEYS[1])
                    else
                        return 0
                    end
                    """,
                    Long.class
            );

    private final StringRedisTemplate redisTemplate;
    private final Duration lockTtl;

    public PaymentReconciliationLockService(
            StringRedisTemplate redisTemplate,
            @Value("${billing.reconciliation.lock-ttl}")
            Duration lockTtl) {

        this.redisTemplate = redisTemplate;
        this.lockTtl = lockTtl;
    }

    public Optional<String> tryAcquire() {

        String lockToken = UUID.randomUUID().toString();

        Boolean acquired =

                redisTemplate.opsForValue()
                        .setIfAbsent(
                                LOCK_KEY,
                                lockToken,
                                lockTtl
                        );

        if (Boolean.TRUE.equals(acquired)) {
            return Optional.of(lockToken);
        }

        return Optional.empty();
    }

    public void release(String lockToken) {

        redisTemplate.execute(
                RELEASE_SCRIPT,
                Collections.singletonList(LOCK_KEY),
                lockToken
        );
    }
}