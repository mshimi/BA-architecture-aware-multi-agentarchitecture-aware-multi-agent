package com.example.demo.getyourguide.internal.application.ports;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.AdminContext;
import com.example.demo.getyourguide.internal.domain.product.GygProduct;
import java.util.function.Supplier;

/** Transactional product command claim and original-result replay, scoped by administrator and environment. */
public interface ProductCommandJournal {
    GygProduct execute(AdminContext context, Object payload, Supplier<GygProduct> action);
}
