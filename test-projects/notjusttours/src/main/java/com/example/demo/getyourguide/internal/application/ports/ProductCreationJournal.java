package com.example.demo.getyourguide.internal.application.ports;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.AdminContext;
import com.example.demo.getyourguide.internal.domain.product.GygProduct;
import java.util.function.Supplier;

/** Atomically claim a command, create/save its product, and retain the original result for retry replay. */
public interface ProductCreationJournal extends ProductCommandJournal {}
