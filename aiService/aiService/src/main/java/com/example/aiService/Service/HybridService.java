package com.example.aiService.Service;

import com.example.aiService.DTO.MetaData;
import org.springframework.stereotype.Service;

@Service
public class HybridService {
    public boolean ruleBased(MetaData data) {

        if (data.getRequestsInLastMinute() > 15) return true;

        if (data.getUserAgent() == null || data.getUserAgent().equalsIgnoreCase("unknown"))
            return true;

        if (data.getBodySize() > 1_000_000) return true;

        return false;
    }
}
