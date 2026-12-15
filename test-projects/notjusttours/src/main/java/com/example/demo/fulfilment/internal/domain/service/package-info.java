/**
 * What one sold thing is, in the parts every kind of sold thing has.
 *
 * <p>A trip, a ride and a pickup are separate classes that will never share a supertype — they must stay free
 * to diverge. What they share instead is exactly this: who is travelling, where from, how it came to be, the
 * questions asked at checkout, the travel document. Each is a value object embedded by all of them.
 *
 * <p><strong>This is the mechanism that keeps the module from being written twice.</strong> Teach a behaviour
 * to the value object here, and every kind that embeds it has the behaviour — with no inheritance, and nothing
 * copied.
 */
package com.example.demo.fulfilment.internal.domain.service;
