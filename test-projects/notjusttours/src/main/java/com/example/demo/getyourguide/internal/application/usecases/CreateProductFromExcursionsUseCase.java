package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.shared.domain.Result;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;

/**
 * Create a local draft from several source excursions and explicitly selected attendance variations.
 * The product and options commit atomically. Validate current sources and copy only selected content.
 * Multilingual overrides are editable snapshots. No remote publication, inventory allocation or
 * future source-change reaction occurs. Identical command retries replay the original result.
 */
public interface CreateProductFromExcursionsUseCase {
    Result<ProductView, Failure> execute(Command command);
    record Command(AdminContext context, ProductCreation.Draft draft) {}
}
