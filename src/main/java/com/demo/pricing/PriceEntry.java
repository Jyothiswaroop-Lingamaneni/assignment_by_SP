
package com.demo.pricing;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;

public class PriceEntry {

    private final String id;
    private final Instant asOf;
    private final Map<String, Object> payload;

    public PriceEntry(String id, Instant asOf, Map<String, Object> payload) {
        this.id = Objects.requireNonNull(id, "id cannot be null");
        this.asOf = Objects.requireNonNull(asOf, "asOf cannot be null");
        this.payload = Map.copyOf(Objects.requireNonNull(payload, "payload cannot be null"));
        
        if (id.isBlank()) {
            throw new IllegalArgumentException("id cannot be empty");
        }
    }

    public String getId() {
        return id;
    }

    public Instant getAsOf() {
        return asOf;
    }

    public Map<String, Object> getPayload() {
        return payload;
    }

    @Override
    public String toString() {
        return "PriceEntry{" +
                "id='" + id + '\'' +
                ", asOf=" + asOf +
                ", payload=" + payload +
                '}';
    }
}
