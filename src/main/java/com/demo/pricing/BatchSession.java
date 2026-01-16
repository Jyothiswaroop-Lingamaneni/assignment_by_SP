
package com.demo.pricing;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

class BatchSession {

    enum State { OPEN, CLOSED, ABORTED }

    private final List<PriceEntry> items = new ArrayList<>();
    private State state = State.OPEN;

    void add(List<PriceEntry> chunk) {
        Objects.requireNonNull(chunk, "chunk cannot be null");
        
        if (state != State.OPEN) {
            throw new IllegalStateException(
                String.format("Cannot add chunk to batch in state: %s", state)
            );
        }
        items.addAll(chunk);
    }

    List<PriceEntry> all() {
        return items;
    }

    void close() {
        state = State.CLOSED;
    }

    void abort() {
        state = State.ABORTED;
        items.clear();
    }

    State getState() {
        return state;
    }
}
