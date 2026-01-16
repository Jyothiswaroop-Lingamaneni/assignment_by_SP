
package com.demo.pricing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PriceStoreServiceTest {

    private PriceStoreService store;

    @BeforeEach
    void setUp() {
        store = new InMemoryPriceStore();
    }

    @Test
    void shouldStoreAndRetrieveLatestPrice() {
        UUID batch = store.openBatch();

        PriceEntry e1 = new PriceEntry("TSLA", Instant.parse("2024-01-01T10:00:00Z"), Map.of("price", 500));
        PriceEntry e2 = new PriceEntry("TSLA", Instant.parse("2024-01-01T11:00:00Z"), Map.of("price", 550));

        store.pushChunk(batch, List.of(e1, e2));
        store.finishBatch(batch);

        PriceEntry latest = store.findLatest("TSLA").orElseThrow();
        assertEquals(550, latest.getPayload().get("price"));
        assertEquals(Instant.parse("2024-01-01T11:00:00Z"), latest.getAsOf());
    }

    @Test
    void shouldSelectLatestByTimestamp() {
        UUID batch = store.openBatch();

        PriceEntry newer = new PriceEntry("IBM", Instant.parse("2024-01-01T15:00:00Z"), Map.of("price", 180));
        PriceEntry older = new PriceEntry("IBM", Instant.parse("2024-01-01T10:00:00Z"), Map.of("price", 160));
        PriceEntry oldest = new PriceEntry("IBM", Instant.parse("2024-01-01T05:00:00Z"), Map.of("price", 150));

        store.pushChunk(batch, List.of(newer, oldest, older));
        store.finishBatch(batch);

        PriceEntry latest = store.findLatest("IBM").orElseThrow();
        assertEquals(180, latest.getPayload().get("price"));
    }

    @Test
    void shouldHandleMultipleInstruments() {
        UUID batch = store.openBatch();

        store.pushChunk(batch, List.of(
                new PriceEntry("AAPL", Instant.parse("2024-01-01T10:00:00Z"), Map.of("price", 150)),
                new PriceEntry("GOOGL", Instant.parse("2024-01-01T10:00:00Z"), Map.of("price", 140)),
                new PriceEntry("MSFT", Instant.parse("2024-01-01T10:00:00Z"), Map.of("price", 380))
        ));
        store.finishBatch(batch);

        assertEquals(150, store.findLatest("AAPL").orElseThrow().getPayload().get("price"));
        assertEquals(140, store.findLatest("GOOGL").orElseThrow().getPayload().get("price"));
        assertEquals(380, store.findLatest("MSFT").orElseThrow().getPayload().get("price"));
    }

    @Test
    void shouldHandleMultipleChunksInBatch() {
        UUID batch = store.openBatch();

        store.pushChunk(batch, List.of(
                new PriceEntry("TSLA", Instant.parse("2024-01-01T10:00:00Z"), Map.of("price", 500))
        ));
        store.pushChunk(batch, List.of(
                new PriceEntry("TSLA", Instant.parse("2024-01-01T11:00:00Z"), Map.of("price", 550))
        ));
        store.pushChunk(batch, List.of(
                new PriceEntry("TSLA", Instant.parse("2024-01-01T12:00:00Z"), Map.of("price", 575))
        ));

        store.finishBatch(batch);

        PriceEntry latest = store.findLatest("TSLA").orElseThrow();
        assertEquals(575, latest.getPayload().get("price"));
    }

    @Test
    void shouldDiscardAbortedBatch() {
        UUID batch = store.openBatch();

        store.pushChunk(batch, List.of(
                new PriceEntry("INFY", Instant.now(), Map.of("price", 1500))
        ));
        store.abortBatch(batch);

        assertTrue(store.findLatest("INFY").isEmpty());
    }

    @Test
    void shouldPreserveExistingPriceWhenNewerBatchAborterEarlierPrice() {
        UUID batch1 = store.openBatch();
        store.pushChunk(batch1, List.of(
                new PriceEntry("AMZN", Instant.parse("2024-01-01T10:00:00Z"), Map.of("price", 170))
        ));
        store.finishBatch(batch1);

        UUID batch2 = store.openBatch();
        store.pushChunk(batch2, List.of(
                new PriceEntry("AMZN", Instant.parse("2024-01-01T09:00:00Z"), Map.of("price", 165))
        ));
        store.abortBatch(batch2);

        assertEquals(170, store.findLatest("AMZN").orElseThrow().getPayload().get("price"));
    }

    @Test
    void shouldHandleMultipleConcurrentBatches() {
        UUID batch1 = store.openBatch();
        UUID batch2 = store.openBatch();

        store.pushChunk(batch1, List.of(
                new PriceEntry("STOCK1", Instant.parse("2024-01-01T10:00:00Z"), Map.of("price", 100))
        ));
        store.pushChunk(batch2, List.of(
                new PriceEntry("STOCK2", Instant.parse("2024-01-01T10:00:00Z"), Map.of("price", 200))
        ));

        store.finishBatch(batch1);
        store.finishBatch(batch2);

        assertEquals(100, store.findLatest("STOCK1").orElseThrow().getPayload().get("price"));
        assertEquals(200, store.findLatest("STOCK2").orElseThrow().getPayload().get("price"));
    }

    @Test
    void shouldReplaceOldPriceWithNewerBatch() {
        UUID batch1 = store.openBatch();
        store.pushChunk(batch1, List.of(
                new PriceEntry("XYZ", Instant.parse("2024-01-01T10:00:00Z"), Map.of("price", 100))
        ));
        store.finishBatch(batch1);

        UUID batch2 = store.openBatch();
        store.pushChunk(batch2, List.of(
                new PriceEntry("XYZ", Instant.parse("2024-01-01T15:00:00Z"), Map.of("price", 120))
        ));
        store.finishBatch(batch2);

        assertEquals(120, store.findLatest("XYZ").orElseThrow().getPayload().get("price"));
    }

    @Test
    void shouldRejectChunkLargerThan1000() {
        UUID batch = store.openBatch();

        List<PriceEntry> oversizedChunk = new java.util.ArrayList<>();
        for (int i = 0; i < 1001; i++) {
            oversizedChunk.add(new PriceEntry(
                    "STOCK" + i,
                    Instant.now(),
                    Map.of("price", 100)
            ));
        }

        assertThrows(IllegalArgumentException.class, () ->
                store.pushChunk(batch, oversizedChunk)
        );

        store.pushChunk(batch, List.of(
                new PriceEntry("VALID", Instant.now(), Map.of("price", 100))
        ));
    }

    @Test
    void shouldRejectPushToNonExistentBatch() {
        UUID fakeBatchId = UUID.randomUUID();

        assertThrows(IllegalArgumentException.class, () ->
                store.pushChunk(fakeBatchId, List.of(
                        new PriceEntry("STOCK", Instant.now(), Map.of("price", 100))
                ))
        );
    }

    @Test
    void shouldRejectPushAfterFinish() {
        UUID batch = store.openBatch();
        store.pushChunk(batch, List.of(
                new PriceEntry("STOCK", Instant.now(), Map.of("price", 100))
        ));
        store.finishBatch(batch);

        assertThrows(IllegalArgumentException.class, () ->
                store.pushChunk(batch, List.of(
                        new PriceEntry("ANOTHER", Instant.now(), Map.of("price", 200))
                ))
        );
    }

    @Test
    void shouldRejectFinishUnknownBatch() {
        UUID fakeBatchId = UUID.randomUUID();

        assertThrows(IllegalArgumentException.class, () ->
                store.finishBatch(fakeBatchId)
        );
    }

    @Test
    void shouldRejectDoubleFinish() {
        UUID batch = store.openBatch();
        store.pushChunk(batch, List.of(
                new PriceEntry("STOCK", Instant.now(), Map.of("price", 100))
        ));
        store.finishBatch(batch);

        assertThrows(IllegalArgumentException.class, () ->
                store.finishBatch(batch)
        );
    }

    @Test
    void shouldTolerateAbortOfNonExistentBatch() {
        UUID fakeBatchId = UUID.randomUUID();
        assertDoesNotThrow(() -> store.abortBatch(fakeBatchId));
    }

    @Test
    void shouldRejectNullIdInFindLatest() {
        assertThrows(IllegalArgumentException.class, () ->
                store.findLatest(null)
        );
    }

    @Test
    void shouldRejectEmptyIdInFindLatest() {
        assertThrows(IllegalArgumentException.class, () ->
                store.findLatest("")
        );
        assertThrows(IllegalArgumentException.class, () ->
                store.findLatest("   ")
        );
    }

    @Test
    void shouldReturnEmptyForNonExistentId() {
        assertTrue(store.findLatest("NONEXISTENT").isEmpty());
    }

    @Test
    void shouldRejectNullInPriceEntry() {
        assertThrows(NullPointerException.class, () ->
                new PriceEntry(null, Instant.now(), Map.of("price", 100))
        );
        assertThrows(NullPointerException.class, () ->
                new PriceEntry("STOCK", null, Map.of("price", 100))
        );
        assertThrows(NullPointerException.class, () ->
                new PriceEntry("STOCK", Instant.now(), null)
        );
    }

    @Test
    void shouldRejectEmptyIdInPriceEntry() {
        assertThrows(IllegalArgumentException.class, () ->
                new PriceEntry("", Instant.now(), Map.of("price", 100))
        );
        assertThrows(IllegalArgumentException.class, () ->
                new PriceEntry("   ", Instant.now(), Map.of("price", 100))
        );
    }

    @Test
    void shouldHandleComplexPayload() {
        UUID batch = store.openBatch();

        Map<String, Object> complexPayload = Map.of(
                "price", 150.50,
                "currency", "USD",
                "source", "NYSE",
                "timestamp", Instant.now().toString()
        );

        PriceEntry entry = new PriceEntry("COMPLEX", Instant.now(), complexPayload);
        store.pushChunk(batch, List.of(entry));
        store.finishBatch(batch);

        PriceEntry retrieved = store.findLatest("COMPLEX").orElseThrow();
        assertEquals(150.50, retrieved.getPayload().get("price"));
        assertEquals("USD", retrieved.getPayload().get("currency"));
    }

    @Test
    void shouldHandleEmptyBatch() {
        UUID batch = store.openBatch();
        store.finishBatch(batch);
        assertTrue(store.findLatest("ANYTHING").isEmpty());
    }

    @Test
    void shouldMakeAllPricesAvailableAtomically() {
        UUID batch = store.openBatch();

        store.pushChunk(batch, List.of(
                new PriceEntry("A", Instant.parse("2024-01-01T10:00:00Z"), Map.of("price", 100)),
                new PriceEntry("B", Instant.parse("2024-01-01T10:00:00Z"), Map.of("price", 200))
        ));

        assertTrue(store.findLatest("A").isEmpty());
        assertTrue(store.findLatest("B").isEmpty());

        store.finishBatch(batch);

        assertTrue(store.findLatest("A").isPresent());
        assertTrue(store.findLatest("B").isPresent());
    }
}
