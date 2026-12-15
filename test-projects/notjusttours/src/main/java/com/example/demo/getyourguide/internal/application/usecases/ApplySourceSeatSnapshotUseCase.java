package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.domain.inventory.SourceSeatSnapshot;
/** Future GYG-owned listeners call this local contract after translating external messages. */
public interface ApplySourceSeatSnapshotUseCase {
    /** Apply a complete authoritative day revision atomically; older/duplicate revisions do not reset claims. */
    void apply(SourceSeatSnapshot snapshot);
}
