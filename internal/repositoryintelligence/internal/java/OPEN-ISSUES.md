# Java reader and call graph: open issues

State: 2026-10-07. Checked against the bytecode (`javap`), ArchUnit, SootUp, WALA and OPAL on four projects. Results are in `D:\programmierung\go-samples\ri-vs-java-tools.md` and `ri-vs-oracle-notjusttours.md`.

Where the call graph stands:

- **Static call edges:**
  - spring-modulith-with-ddd, spring-modular-monolith and meridian-erp: 100%
  - notjusttours: 98.5% (21,119 of 21,432); 313 missing; no wrong edge
- **Call graph with implementations, compared with SootUp, WALA and OPAL (CHA):**
  - the three samples: 100%
  - notjusttours: 99.0–99.2%
- **Overloads in notjusttours:** 603 chosen, all right; 27 left open.

| # | Issue | Evidence | Fix | Effort |
|---|---|---|---|---|
| J1 | **Implementations further down are not followed.** `CallGraph.Overriders` returns only direct subtypes. For `class C extends B`, where B implements interface A, C is never reached from a call on A. | The CHA tools reach these implementations | Collect the subtypes transitively in `Overriders` (callgraph/overriders.go), with a seen set | small |
| J2 | **`super.method()` calls are probably not resolved** (to verify). | Tool-only edges such as `AdminRegisterExcursionRequest.toCommand → RegisterExcursionRequest.toCommand` | In `receiverType`, treat the receiver `super` as the first superclass | small |
| J3 | **`Map.Entry` chains:** in `map.entrySet().stream()…e.getKey()`, the type of `e` is unknown. | Part of the 313 missing edges | Add `entrySet` → `Set<Map.Entry<K, V>>` and `getKey`/`getValue` on `Entry<K, V>` to `libraryReturnType` (callgraph/lambdas.go) | small |
| J4 | **Lambdas whose type comes from the enclosing method**, e.g. `Comparator<Supplier> comparator() { return Comparator.comparing(s -> …); }`. | Part of the 313 | When a lambda helper is the returned expression, take the element type from the method's return type `Comparator<T>` / `Function<T, R>` | medium |
| J5 | **Generic helpers that take a `Map`**, e.g. `mapStrings(Map<Language, T> values, Function<T, String> f)`. | Part of the 313 | In `methodTypeFromArguments`, also bind `T` from a `Map<K, T>` argument (the value type), not only from `List<T>` | small |
| J6 | **27 overloads stay open.** | Bytecode check (OVERLOAD OPEN) | Mostly arguments of type `Object` or a type variable, which can't always be decided; check the remaining cases one by one | medium |
| J7 | **Calls inside anonymous and local classes count for the enclosing method.** | 17 "extra" edges against the bytecode | A design choice (the calls do run there). Model the class separately only if a consumer needs it | – |

Rules for every fix:
- Add a unit test for the case.
- Run the bytecode comparison again.
- Accept a change only if there is still **no wrong edge** and no wrong overload.
