package com.example.demo.excursionref;

/**
 * The shape of data a {@code BookingField} collects — drives which HTML input the checkout form renders and
 * how the value is validated. {@link #SELECT} additionally carries a list of options.
 */
public enum BookingFieldType {

    TEXT("Text"),
    EMAIL("Email"),
    TEL("Phone"),
    DATE("Date"),
    SELECT("Select");

    private final String displayName;

    BookingFieldType(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    /** Whether this type uses the {@code selectOptions} list. */
    public boolean hasOptions() {
        return this == SELECT;
    }
}
