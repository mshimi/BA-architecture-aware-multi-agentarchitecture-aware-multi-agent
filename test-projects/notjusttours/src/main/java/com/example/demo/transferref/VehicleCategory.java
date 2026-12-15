package com.example.demo.transferref;

/**
 * The kind of a vehicle — its body / segment class, independent of the concrete model. For example a
 * {@code Toyota Corolla} is a {@link #SEDAN} and a {@code VW Golf} a {@link #HATCHBACK}. Part of the
 * {@code transferref} module's public vocabulary (lives in the module root so views / ports can reference it).
 */
public enum VehicleCategory {
    SEDAN,
    HATCHBACK,
    SUV,
    VAN,
    MINIBUS,
    BUS,
    LIMOUSINE
}
