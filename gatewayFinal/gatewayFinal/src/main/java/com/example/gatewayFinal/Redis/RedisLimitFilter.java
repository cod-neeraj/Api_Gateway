package com.example.gatewayFinal.Redis;

import com.example.gatewayFinal.DTO.MetaData;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.core.Ordered;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;

@Slf4j
@RequiredArgsConstructor
@Component
public class RedisLimitFilter implements GlobalFilter, Ordered {

    private final ReactiveStringRedisTemplate redisTemplate;
    private final KafkaTemplate<String, MetaData> kafkaTemplate;

    private static final int MAX_REQUESTS = 10;
    private static final Duration WINDOW = Duration.ofMinutes(1);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {

        String path = exchange.getRequest().getURI().getPath();

        if (path.startsWith("/api/auth") || path.startsWith("/actuator")) {
            return chain.filter(exchange);
        }

        String clientIp = getClientIp(exchange);
        String rateKey = "rate:" + clientIp;
        String blockKey = "blocked:" + clientIp;

        return redisTemplate.opsForValue().get(blockKey)
                .defaultIfEmpty("false")
                .flatMap(blockValue -> handleRequest(blockValue, exchange, chain, clientIp, rateKey, blockKey));
    }

    private Mono<Void> handleRequest(String blockValue,
                                     ServerWebExchange exchange,
                                     GatewayFilterChain chain,
                                     String clientIp,
                                     String rateKey,
                                     String blockKey) {

        if ("true".equals(blockValue)) {
            log.warn("IP already blocked: {}", clientIp);
            exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
            return exchange.getResponse().writeWith(
                    Mono.just(exchange.getResponse()
                            .bufferFactory()
                            .wrap("Blocked by security system".getBytes()))
            );
        }

        return redisTemplate.opsForValue().get(rateKey)
                .defaultIfEmpty("0")
                .flatMap(currentCount -> handleRateLimit(
                        currentCount, exchange, chain, clientIp, rateKey, blockKey
                ));
    }

    private Mono<Void> handleRateLimit(String currentCount,
                                       ServerWebExchange exchange,
                                       GatewayFilterChain chain,
                                       String clientIp,
                                       String rateKey,
                                       String blockKey) {

        int count = Integer.parseInt(currentCount);

        if (count >= MAX_REQUESTS) {
            log.warn("Rate limit exceeded for IP: {}", clientIp);
            return redisTemplate.opsForValue()
                    .set(blockKey, "true", Duration.ofMinutes(5))
                    .then(Mono.defer(() -> {
                        exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
                        return exchange.getResponse().writeWith(
                                Mono.just(exchange.getResponse()
                                        .bufferFactory()
                                        .wrap("Too many requests. Try again later.".getBytes()))
                        );
                    }));
        }

        return incrementAndForward(exchange, chain, clientIp, rateKey, count);
    }

    private Mono<Void> incrementAndForward(ServerWebExchange exchange,
                                           GatewayFilterChain chain,
                                           String clientIp,
                                           String rateKey,
                                           int count) {

        return redisTemplate.opsForValue().increment(rateKey)
                .flatMap(newCount -> {
                    if (newCount != null && newCount == 1) {
                        return redisTemplate.expire(rateKey, WINDOW)
                                .thenReturn(newCount);
                    }
                    return Mono.just(newCount);
                })
                .then(chain.filter(exchange))
                .doOnSuccess(v -> Mono.fromRunnable(
                                () -> sendToKafka(exchange, clientIp, count))
                        .subscribeOn(Schedulers.boundedElastic())
                        .subscribe()
                );
    }

    private void sendToKafka(ServerWebExchange exchange, String clientIp, int count) {
        try {
            MetaData metaData = MetaData.builder()
                    .ipAddress(clientIp)
                    .endpoint(exchange.getRequest().getURI().getPath())
                    .method(exchange.getRequest().getMethod().name())
                    .userAgent(exchange.getRequest().getHeaders().getFirst("User-Agent"))
                    .requestsInLastMinute(count)
                    .bodySize(exchange.getRequest().getHeaders().getContentLength())
                    .timestamp(System.currentTimeMillis())
                    .build();

            kafkaTemplate.send("request-events", metaData);
            log.info("Sent to Kafka — IP: {} endpoint: {}", clientIp, metaData.getEndpoint());

        } catch (Exception e) {
            log.error("Kafka send failed: {}", e.getMessage());
        }
    }

    @Override
    public int getOrder() {
        return -2;
    }

    private String getClientIp(ServerWebExchange exchange) {
        String forwarded = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
        if (forwarded != null && !forwarded.isEmpty()) {
            return forwarded.split(",")[0].trim();
        }
        return exchange.getRequest()
                .getRemoteAddress()
                .getAddress()
                .getHostAddress();
    }
}