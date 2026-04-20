package com.example.gatewayFinal.Controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@Slf4j
public class FallBackController {

    @GetMapping("/fallback/users")
    public Mono<ResponseEntity<String>> userFallback() {
        log.warn("User service is down - returning fallback");
        return Mono.just(ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .body("User Service is temporarily down. Please try again later!"));
    }

    @GetMapping("/fallback/products")
    public Mono<ResponseEntity<String>> productFallback() {
        log.warn("Product service is down - returning fallback");
        return Mono.just(ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .body("Product Service is temporarily down. Please try again later!"));
    }

    @GetMapping("/fallback/orders")
    public Mono<ResponseEntity<String>> orderFallback() {
        log.warn("Order service is down - returning fallback");
        return Mono.just(ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .body("Order Service is temporarily down. Please try again later!"));
    }
}
