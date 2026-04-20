package com.example.aiService.Service;

import com.example.aiService.DTO.MetaData;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.Duration;

@Service
@RequiredArgsConstructor
@Slf4j
public class AiService {

    private final ReactiveStringRedisTemplate redisTemplate;
    private final GeminiClient geminiClient;
    private final HybridService detectionService;

    @KafkaListener(topics = "request-events", groupId = "ai-group")
    public void consume(MetaData data) {

        // Step 1 — rule based first (no API call needed)
        if (detectionService.ruleBased(data)) {
            block(data.getIpAddress(), "RULE");
            return;
        }

        // Step 2 — check Redis cache before calling Gemini
        String cacheKey = "gemini:analyzed:" + data.getIpAddress();
        redisTemplate.opsForValue().get(cacheKey)
                .defaultIfEmpty("none")
                .flatMap(cached -> {

                    // Already analyzed this IP recently — skip Gemini call
                    if (!"none".equals(cached)) {
                        if ("SUSPICIOUS".equals(cached)) {
                            block(data.getIpAddress(), "AI-CACHED");
                        }
                        return Mono.empty();
                    }

                    // Call Gemini only if not cached
                    return geminiClient.analyze(data)
                            .flatMap(response -> {
                                boolean suspicious = response.contains("SUSPICIOUS");

                                // Cache result for 2 minutes
                                return redisTemplate.opsForValue()
                                        .set(cacheKey,
                                                suspicious ? "SUSPICIOUS" : "NORMAL",
                                                Duration.ofMinutes(2))
                                        .doOnSuccess(v -> {
                                            if (suspicious) {
                                                block(data.getIpAddress(), "AI");
                                            }
                                        });
                            })
                            .onErrorResume(error -> {
                                log.error("AI failed, skipping: {}", error.getMessage());
                                return Mono.empty();
                            });
                })
                .subscribe();
    }

    private void block(String ip, String source) {
        redisTemplate.opsForValue()
                .set("blocked:" + ip, "true", Duration.ofMinutes(10))
                .subscribe();

        log.warn("🚫 Blocked IP {} via {}", ip, source);
    }
}