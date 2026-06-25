package com.orlovvl.cryptoanalyzer.loader.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.HashMap;
import java.util.Map;

@Data
@NoArgsConstructor
public class CoinGeckoSimplePriceResponse {

    private Map<String, Map<String, Object>> data = new HashMap<>();

    @JsonAnySetter
    public void setAny(String key, Object value) {
        if (value instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) value;
            data.put(key, map);
        }
    }
}