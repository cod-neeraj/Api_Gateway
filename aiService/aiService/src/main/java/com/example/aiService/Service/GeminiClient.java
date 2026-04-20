package com.example.aiService.Service;

import com.example.aiService.DTO.MetaData;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;


@Service
public class GeminiClient {

    private final WebClient webClient;

    private final String API_KEY = "AIzaSyApnPrxab2hedlCD1Qbpu9VURlc_vGRaxA";

    public GeminiClient() {
        this.webClient = WebClient.builder()
                .baseUrl("https://generativelanguage.googleapis.com")
                .build();
    }

    public Mono<String> analyze(MetaData data) {

        String prompt = buildPrompt(data);

        return webClient.post()
                .uri(uriBuilder -> uriBuilder
                        .path("/v1beta/models/gemini-2.0-flash:generateContent")
                        .queryParam("key", API_KEY)
                        .build())
                .bodyValue(Map.of(
                        "contents", List.of(
                                Map.of("parts", List.of(
                                        Map.of("text", prompt)
                                ))
                        )
                ))
                .retrieve()
                .bodyToMono(String.class);
    }

    private String buildPrompt(MetaData data) {
        return """
                Analyze request behavior and respond ONLY with:
                SUSPICIOUS or NORMAL
                
                IP: %s
                Endpoint: %s
                Method: %s
                Requests/min: %d
                UserAgent: %s
                BodySize: %d
                """.formatted(
                data.getIpAddress(),
                data.getEndpoint(),
                data.getMethod(),
                data.getRequestsInLastMinute(),
                data.getUserAgent(),
                data.getBodySize()
        );
    }
}