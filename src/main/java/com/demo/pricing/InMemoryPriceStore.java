
package com.demo.pricing;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryPriceStore implements PriceStoreService {

    private static final Logger log = LoggerFactory.getLogger(InMemoryPriceStore.class);
    private static final int CHUNK_SIZE_LIMIT = 1000;

    private final Map<UUID, BatchSession> activeBatches = new ConcurrentHashMap<>();
    private final Map<String, PriceEntry> latestPrices = new ConcurrentHashMap<>();

    @Override
    public UUID openBatch() {
        UUID id = UUID.randomUUID();
        activeBatches.put(id, new BatchSession());
        log.info("Batch opened: {}", id);
        return id;
    }

    @Override
    public void pushChunk(UUID batchId, List<PriceEntry> entries) {
        if (entries == null) {
            throw new IllegalArgumentException("Entries cannot be null");
        }
        
        if (entries.size() > CHUNK_SIZE_LIMIT) {
            throw new IllegalArgumentException(
                String.format("Chunk size %d exceeds limit of %d", entries.size(), CHUNK_SIZE_LIMIT)
            );
        }

        BatchSession batch = activeBatches.get(batchId);
        if (batch == null) {
            throw new IllegalArgumentException("Batch not found or already closed: " + batchId);
        }

        synchronized (batch) {
            batch.add(entries);
            log.debug("Uploaded {} records into batch {}", entries.size(), batchId);
        }
    }

    @Override
    public void finishBatch(UUID batchId) {
        BatchSession batch = activeBatches.remove(batchId);
        if (batch == null) {
            throw new IllegalArgumentException("Batch not found or already closed: " + batchId);
        }

        synchronized (batch) {
            batch.close();
            batch.all().forEach(entry ->
                latestPrices.merge(
                    entry.getId(),
                    entry,
                    (oldVal, newVal) ->
                        newVal.getAsOf().isAfter(oldVal.getAsOf()) ? newVal : oldVal
                )
            );
            log.info("Batch completed: {} with {} entries", batchId, batch.all().size());
        }
    }

    @Override
    public void abortBatch(UUID batchId) {
        BatchSession batch = activeBatches.remove(batchId);
        if (batch != null) {
            synchronized (batch) {
                batch.abort();
                log.warn("Batch aborted: {}", batchId);
            }
        }
    }

    @Override
    public Optional<PriceEntry> findLatest(String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id cannot be null or empty");
        }
        return Optional.ofNullable(latestPrices.get(id));
    }
}
