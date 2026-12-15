# Spring Boot layer: open issues

State: 2026-10-07. Endpoints and test methods were checked against the compiled annotations (`javap`) and match exactly:
- endpoints: 6, 26, 274 and 699
- test methods: 15, 53, 3 and 2,796

In notjusttours, 924 of 963 request URLs in tests are matched to an endpoint. The other 39 are deliberate: security probes, 404 and 405 tests, actuator and swagger.

| # | Issue | Fix | Effort |
|---|---|---|---|
| B1 | **Mappings declared on an interface aren't read.** Controllers that implement generated OpenAPI interfaces (`implements OrdersApi`) get no endpoints. This is also mentioned in the comment of `endpoints.Find`. | In `endpoints/find.go`, also read the `@…Mapping` annotations (class and methods) of the interfaces the controller implements; the handler stays the controller method | small–medium |
| B2 | **Functional routes** (`RouterFunction`, `route().GET("/x", handler::m)`) and WebFlux aren't supported. | A second endpoint reader for `RouterFunctions` builders; the handler is the method reference | medium |
| B3 | **An event must be created in the same method that publishes it.** In `publishEvent(event)`, where `event` comes from a factory method, a parameter or a field, the event type is lost, and with it the link to the listeners (tracer and test index). | In `walk.event` and `testFinder.listenersOf`, find the type of the `publishEvent` argument with the call graph's type inference, not only from `new X(...)` | small |
| B4 | **Test requests through generated OpenAPI clients** aren't matched to endpoints. | Treat calls of generated client classes like requests (as the Go analyzer does): the method and path come from the client's annotations | medium |
| B5 | **Placeholders:** only `application.properties`/`.yml` and the defaults of environment variables are read; `application-{profile}` files are not. | Read profile files too, marked with their profile, so a path can have one value per profile | small |
| B6 | **Framework callers** come from a fixed list of annotations and interfaces (`frameworkCalls`, `frameworkMethods` in trace/framework.go). Not covered: e.g. `@EventListener(ApplicationReadyEvent.class)`, `@Async`, Spring Batch steps, `@Cacheable` proxies. | Extend the lists, with a unit test for each | small |
| B7 | **Library steps leave out JDK types on purpose**, and static calls on library classes (`ResponseEntity.ok`) are not shown. | Keep as is unless a consumer needs them; then add them behind a step-kind filter | – |
| B8 | **Test links stop at level 5** (`model.MaxTestLevel`). Some real links fall just past it, e.g. after more exact overloads added a level. | Keep the limit, but report how many tests were cut off at the limit | small |

Rules for every fix:
- Add a unit test.
- Compare endpoints and test methods with the bytecode again.
- Read samples of the test links that changed in the source.
