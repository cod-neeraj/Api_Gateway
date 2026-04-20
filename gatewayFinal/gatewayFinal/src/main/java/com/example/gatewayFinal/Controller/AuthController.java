package com.example.gatewayFinal.Controller;


import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.web.bind.annotation.*;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final String SECRET = "d9f3c7a1b4e8f6a2c0d5e7f9b1a3c6d8e2f4a7b9c1d3e5f7a9b2c4d6e8f0a1b3";

    @GetMapping("/token")
    public Map<String, String> generateToken(@RequestParam String username) {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));

        String token = Jwts.builder()
                .subject(username)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 1000 * 60 * 60)) // 1 hour
                .signWith(key)
                .compact();

        return Map.of("token", token, "username", username);
    }
}
