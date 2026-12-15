/**
 * The fulfilment domain — what was sold, what has happened to it, and what it comes to.
 *
 * <h2>Read this first</h2>
 *
 * Every other module in this codebase is a <strong>tree</strong>: {@code catalog} is one aggregate with
 * sub-concepts, {@code cart} is two sub-contexts with different lifecycles. Fulfilment is neither. It is a
 * <strong>matrix</strong> — a handful of KINDS of thing that can be sold, crossed with a handful of CONCERNS
 * that apply to all of them:
 *
 * <pre>
 *                     cancel   adjust money   operate   progress state   close
 *   excursion/Trip      ✓            ✓           ✓             ✓           ✓
 *   transfer/Ride       ✓            ✓           ✓             ✓           ✓
 *   excursion/Pickup    ✓            ✓           ✓             –           –
 *   safari/…            ✓            ✓           ✓             ✓           ✓
 * </pre>
 *
 * This package tree follows the <strong>concern</strong> axis. It used to follow the kind axis, and that is
 * exactly what went wrong: every concern was written once per row. The cancellation arithmetic existed verbatim
 * in three classes and the copies had begun to drift; the pickup-time state existed twice in full, with
 * identical column names and different enum values.
 *
 * <h2>The rule</h2>
 *
 * <blockquote>
 * <strong>Rules live in a concern package. State lives on the entity. Assignment is the only thing an entity
 * does.</strong>
 * </blockquote>
 *
 * A concern class takes values and returns values. It never holds a reference to an entity, and it never
 * mutates one. An entity's method reads: <em>ask the guard, ask the calculator, assign the answer</em> — three
 * lines, no arithmetic, no policy.
 *
 * <p>If you are about to write a rule inside {@code Trip} or {@code Ride}, it belongs in a concern package. If
 * you are about to write a second copy of one, it is already there.
 *
 * <h2>How two independent entities share code</h2>
 *
 * {@code Trip} and {@code Ride} are unrelated classes and will stay that way — they must be free to diverge,
 * and a shared supertype is the thing that quietly stops that. They share code by two other means, and only
 * these two:
 *
 * <ol>
 *   <li><strong>They embed the same value objects.</strong> {@code CustomerState}, {@code SupplierState},
 *       {@code BookingFields}, {@code Origin}, {@code Party}, {@code Sales}, {@code Cost},
 *       {@code CancellationPolicy}, {@code Cancellation} — one class each, embedded by both. Teach the value
 *       object a behaviour and every kind that embeds it has the behaviour, with nothing copied.</li>
 *   <li><strong>They call the same stateless rule classes.</strong> {@code money.Settlement} works out what a
 *       cancellation comes to; {@code cancellation.CancellationRules} decides whether one may happen at all.
 *       Both take figures and return figures.</li>
 * </ol>
 *
 * There is no third way. A new kind of sold thing is a new row: it embeds the same value objects, calls the
 * same rules, and adds only what is peculiar to it.
 *
 * <h2>Where things live</h2>
 *
 * <table border="1">
 *   <caption>The concern packages</caption>
 *   <tr><th>package</th><th>holds</th></tr>
 *   <tr><td>{@code agreement}</td><td>the purchase itself — {@code Booking} and its two status axes, the
 *       totals and their histories, the payments, the reference, the repository port</td></tr>
 *   <tr><td>{@code service}</td><td>the parts every sold thing has — who is travelling, where from, how it came
 *       to be, the checkout answers</td></tr>
 *   <tr><td>{@code lifecycle}</td><td>the two state machines a sold thing moves through — with the customer,
 *       and with the supplier</td></tr>
 *   <tr><td>{@code money}</td><td>every figure and all the arithmetic on it, including the one place a
 *       cancellation's four figures are worked out</td></tr>
 *   <tr><td>{@code cancellation}</td><td>the frozen policy, the request, the record, the settlement, the
 *       guards</td></tr>
 *   <tr><td>{@code operations}</td><td>what happened on the day — outcomes reached by delivering rather than by
 *       calling off</td></tr>
 *   <tr><td>{@code excursion}</td><td>one booking, one trip, for its whole life</td></tr>
 *   <tr><td>{@code transfer}</td><td>one booking, several drives, each settling on its own</td></tr>
 *   <tr><td>{@code safari}</td><td>not built yet — a third row, when it comes</td></tr>
 * </table>
 *
 * <p>There is deliberately no {@code common} package. It existed, it reached twenty-one files, and every one of
 * them turned out to be something in particular. "Common" is where a concern goes to stop being findable.
 *
 * <h2>Two things that will bite you</h2>
 *
 * <ol>
 *   <li><strong>Events publish on save, and only on save.</strong> {@code Booking.publish} registers events onto
 *       {@code AbstractAggregateRoot}; it is Spring Data's repository proxy that drains the queue when
 *       {@code BookingRepository.save} is called. A booking mutated and left to a dirty-check flush publishes
 *       <em>nothing at all</em>, with no error. Mutate through the aggregate and save through the port.</li>
 *   <li><strong>Do not adopt {@code shared.domain.Result} here.</strong> {@code Result.failure} inside
 *       {@code @Transactional} commits whatever was already mutated. These operations throw typed exceptions —
 *       {@code BookingException}, {@code TripException}, {@code RideException} — so the transaction rolls
 *       back.</li>
 * </ol>
 */
package com.example.demo.fulfilment.internal.domain;
