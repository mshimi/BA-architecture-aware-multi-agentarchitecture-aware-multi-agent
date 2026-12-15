/**
 * The office's composite acts — one call carrying a whole business decision.
 *
 * <p>The other packages hold single-purpose actions and stay kind- or service-shaped; this one holds the
 * surfaces the ADMIN endpoints speak, where "cancel free of charge for weather, supplier released, note for
 * the file" is one decision and must commit as one act. A composite here ORCHESTRATES what the domain
 * already knows how to do — it validates the ask (figures against standing figures, mode against shape)
 * and hands ONE request to the aggregate; it never re-implements a settlement or bypasses a gate.
 *
 * <p>The test for whether something belongs here: it exists because an admin screen offers it as one
 * button, and performing it as separate calls would let the middle one fail alone.
 */
package com.example.demo.fulfilment.internal.application.usecase.admin;
