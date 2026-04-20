package com.example.gatewayFinal.DTO;

import lombok.*;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class MetaData {
    private String ipAddress;
    private String endpoint;
    private String method;

    private String userAgent;

    private int requestsInLastMinute;
    private long bodySize;

    private long timestamp;
}
