package com.example.demo.getyourguide.internal.web.inbound.response;

/** How a ticket code renders on GetYourGuide's voucher — their fixed list. */
public enum GygTicketCodeType {
    TEXT,
    BARCODE_CODE39,
    BARCODE_CODE128,
    QR_CODE,
    DATA_MATRIX,
    EAN_13,
    ITF,
    AZTEC;
}
