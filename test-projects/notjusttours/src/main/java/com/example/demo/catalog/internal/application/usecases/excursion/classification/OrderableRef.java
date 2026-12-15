package com.example.demo.catalog.internal.application.usecases.excursion.classification;

/** The three assigned-reference collections an excursion may arrange in its own display order. */
public enum OrderableRef {
    CATEGORY,
    /** The whole info block — shared info-item ids and the excursion's own custom lines, one flat list. */
    INFO_ITEM,
    REVIEW_POINT
}
