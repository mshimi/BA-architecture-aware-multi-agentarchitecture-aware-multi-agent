package com.example.demo.getyourguide.internal.domain.booking;

/** Domain ticket-code format; wire DTO conversion belongs to adapters. */
public enum TicketCodeType {
    TEXT,
    BARCODE_CODE39,
    BARCODE_CODE128,
    QR_CODE,
    DATA_MATRIX,
    EAN_13,
    ITF,
    AZTEC
}

