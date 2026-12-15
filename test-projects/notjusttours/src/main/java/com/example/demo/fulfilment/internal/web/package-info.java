/**
 * The module's HTTP surface, split by audience: {@code customer} for what a guest may do to their own booking,
 * {@code admin} for the back office's full control. Each audience has its own {@code input} package — the two
 * do not share request classes, because what they are allowed to express differs: a customer can only cancel
 * per the contract they bought under; an admin can override.
 *
 * <p>Controllers translate HTTP and nothing else: reads are answered by {@code internal.queries}' readers
 * (which own the repositories, mappers and view records), writes by the {@code internal.application} use
 * cases.
 */
package com.example.demo.fulfilment.internal.web;
