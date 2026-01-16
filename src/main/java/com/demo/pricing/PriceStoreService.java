
package com.demo.pricing;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PriceStoreService {

    UUID openBatch();

    void pushChunk(UUID batchId, List<PriceEntry> entries);

    void finishBatch(UUID batchId);

    void abortBatch(UUID batchId);

    Optional<PriceEntry> findLatest(String id);
}
