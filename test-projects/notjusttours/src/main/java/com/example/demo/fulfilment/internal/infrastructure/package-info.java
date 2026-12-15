/**
 * The adapters — the implementations of the ports that {@code domain} and {@code application} declare: the JPA
 * booking repository, the random booking-reference minter, the voucher asset plumbing — anything that talks to
 * a machine outside this module.
 *
 * <p>Dependencies point inward only. This package knows about the domain; the domain does not know about this
 * package. The entities brought their own tables (nothing here touches the retired {@code bookings} table),
 * which is what kept the old-module cutover reversible while both were live.
 */
package com.example.demo.fulfilment.internal.infrastructure;
