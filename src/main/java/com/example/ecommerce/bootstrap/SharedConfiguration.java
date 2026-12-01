package com.example.ecommerce.bootstrap;

import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.EventPublisher;
import com.example.ecommerce.shared.application.port.IdGenerator;
import com.example.ecommerce.shared.application.port.IdempotencyStore;
import com.example.ecommerce.shared.application.port.InboxStore;
import com.example.ecommerce.shared.application.port.OutboxStore;
import com.example.ecommerce.shared.application.port.RateLimiter;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.infrastructure.id.UuidGenerator;
import com.example.ecommerce.shared.infrastructure.idempotency.IdempotencyJpaRepository;
import com.example.ecommerce.shared.infrastructure.idempotency.IdempotencyStoreAdapter;
import com.example.ecommerce.shared.infrastructure.inbox.InboxStoreAdapter;
import com.example.ecommerce.shared.infrastructure.messaging.KafkaEventPublisher;
import com.example.ecommerce.shared.infrastructure.messaging.LoggingEventPublisher;
import com.example.ecommerce.shared.infrastructure.messaging.OutboxDispatcher;
import com.example.ecommerce.shared.infrastructure.outbox.OutboxJpaRepository;
import com.example.ecommerce.shared.infrastructure.outbox.OutboxStoreAdapter;
import com.example.ecommerce.shared.infrastructure.persistence.UnitOfWorkAdapter;
import com.example.ecommerce.shared.infrastructure.ratelimit.InMemoryRateLimiter;
import com.example.ecommerce.shared.infrastructure.ratelimit.RedisRateLimiter;
import com.example.ecommerce.shared.infrastructure.time.SystemClock;
import com.example.ecommerce.shared.infrastructure.web.ProblemDetailsWriter;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.ObjectMapper;

/**
 * Infrastructure beans shared by every module. The application layer declares the ports; this
 * class is the only place that decides which implementation satisfies them.
 */
@Configuration(proxyBeanMethods = false)
public class SharedConfiguration {

    @Bean
    public Clock clock() {
        return new SystemClock();
    }

    /** Used by the security filter chain, which answers before Spring MVC's error handling runs. */
    @Bean
    public ProblemDetailsWriter problemDetailsWriter(ObjectMapper objectMapper) {
        return new ProblemDetailsWriter(objectMapper);
    }

    @Bean
    public IdGenerator idGenerator() {
        return new UuidGenerator();
    }

    @Bean
    public UnitOfWork unitOfWork(PlatformTransactionManager transactionManager) {
        return new UnitOfWorkAdapter(transactionManager);
    }

    @Bean
    public OutboxStore outboxStore(OutboxJpaRepository repository, IdGenerator idGenerator,
                                   AppProperties properties,
                                   @Value("${spring.application.name:ecommerce-backend}") String producer) {
        return new OutboxStoreAdapter(repository, idGenerator, properties.messaging().topicPrefix(), producer);
    }

    @Bean
    public InboxStore inboxStore(EntityManager entityManager) {
        return new InboxStoreAdapter(entityManager);
    }

    @Bean
    public IdempotencyStore idempotencyStore(IdempotencyJpaRepository repository, IdGenerator idGenerator) {
        return new IdempotencyStoreAdapter(repository, idGenerator);
    }

    /**
     * Redis is only used when explicitly selected: the in-memory limiter needs no extra
     * infrastructure and is correct for a single instance.
     */
    @Bean
    public RateLimiter rateLimiter(AppProperties properties, StringRedisTemplate redisTemplate) {
        return "redis".equalsIgnoreCase(properties.cache().type())
                ? new RedisRateLimiter(redisTemplate)
                : new InMemoryRateLimiter();
    }

    @Bean
    public EventPublisher eventPublisher(AppProperties properties,
                                         org.springframework.beans.factory.ObjectProvider<KafkaTemplate<String, String>> kafkaTemplate) {
        if ("kafka".equalsIgnoreCase(properties.messaging().type())) {
            KafkaTemplate<String, String> template = kafkaTemplate.getIfAvailable();
            if (template != null) {
                return new KafkaEventPublisher(template, 10);
            }
        }
        return new LoggingEventPublisher();
    }

    @Bean
    public OutboxDispatcher outboxDispatcher(OutboxStore outboxStore, EventPublisher eventPublisher, Clock clock,
                                             AppProperties properties) {
        return new OutboxDispatcher(outboxStore, eventPublisher, clock, properties.outbox().batchSize(),
                properties.outbox().maxAttempts());
    }

    @Bean
    public com.example.ecommerce.shared.application.PurgeRetentionRecords purgeRetentionRecords(
            IdempotencyStore idempotencyStore, InboxStore inboxStore, Clock clock, AppProperties properties) {
        return new com.example.ecommerce.shared.application.PurgeRetentionRecords(idempotencyStore, inboxStore,
                clock, properties.checkout().idempotencyTtl(), properties.messaging().inboxRetention());
    }
}
