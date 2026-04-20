package com.example.aiService.DTO;

import lombok.*;

import javax.annotation.processing.Generated;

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
