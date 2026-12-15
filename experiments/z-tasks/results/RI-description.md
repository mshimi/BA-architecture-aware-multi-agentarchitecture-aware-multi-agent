# Repository Intelligence (RI) in harness v2.7.0

Describes the Repository Intelligence of the harness `multi_agent` at tag `v2.7.0` (commit `7f4ce43`) for a
Java Spring Boot / Spring Modulith project: what it is, its Go API with every method and return type, the six
agent tools with their arguments and JSON answers, the prepared context, the gate, and how the Java analyzer
reads the project. Examples come from running the tools on notjusttours (`cmd/toolcall`, read-only).

Source: `internal/repositoryintelligence` (API, engine, `taskcontext`), `internal/tools/intelligence`
(tools and gate), `internal/repositoryintelligence/internal/java` (the analyzers).

## 1. What it is

The RI is a Go service that reads the source files of a project, builds a model of it, and answers questions
about it in repository concepts only: modules, dependencies, violations, methods, endpoints, traces, tests.
No JVM runs. The Spring Modulith conventions (module detection, exposed types, dependency kinds, the three
rules) are re-implemented in Go from the source text, so an answer is available in about one second and
after every file change.

It is used in three places of a run:

| Use | Who | What |
|---|---|---|
| Prepared context | the manager (ri_manager, ri_manager+gate) | a text block at the start of the planning conversation: the types, modules, violations and tests the task is about, plus suggested `ri_` calls |
| Tools | the manager; in ri_manager+gate also the coder (`ri_violations` only) | six `ri_` tools next to `read_file`, `search_code`, etc. |
| Gate and evaluation | the engine | a snapshot of the module rules at run start, compared after every write (gate) and at the end (evaluation) |

The baseline condition has none of the three.

## 2. Go API

One interface, `RepositoryIntelligence`, made of `Lifecycle` and `Query`. `New(projectPath)` returns it. All
methods are safe for concurrent use: questions take a read lock, the lifecycle a write lock, so a question
waits while the project is analyzed again.

### 2.1 Lifecycle

| Method | Returns | What it does |
|---|---|---|
| `Initialize(ctx)` | `InitResult, error` | picks the first analyzer whose `Supports` is true (order: Spring Modulith, Spring Boot, Go modules, Go HTTP), runs `Analyze` on the whole project, stores the knowledge |
| `FilesChanged()` | nothing | marks the knowledge stale; called by `apply_patch`, `move_file`, `delete_file` and `run_command` after a successful change |
| `Synchronize(ctx)` | `SyncResult, error` | when stale: analyzes the whole project again (not only the changed files); otherwise returns the current snapshot. Every `ri_` tool and the gate call it first |
| `Status(ctx)` | `Status, error` | the state, the snapshot id and a message |

```go
type InitResult struct {
    SnapshotID string        // time of the analysis, "20261121-153236.749"
    Analyzer   string        // "java-spring-modulith" or "java-spring-boot"
    Modules    int
    Violations int
    Warnings   []string      // caveats of the analyzer, see 6.9
    Duration   time.Duration
}
type SyncResult struct { SnapshotID string; Reanalyzed bool; Duration time.Duration }
type Status     struct { State State; SnapshotID string; Message string }
```

States: `initializing`, `ready`, `stale` (files changed since the analysis), `blocked_by_build` (the analyzer
failed, e.g. no `@SpringBootApplication` class), `unsupported_project` (no analyzer supports the project).

### 2.2 Query

Every question takes a `Filter`. An item must pass all set fields; the zero value means no limit.

```go
type Filter struct {
    Scope     Scope    // one part of the project
    Kinds     []string // only items of these kinds; what a kind is depends on the question
    Depth     int      // only items up to this level away (Tests)
    Limit     int      // most items in the answer
    Detail    Detail   // "names", "signatures" or "full" (default full)
    MaxTokens int      // largest answer, 4 characters of JSON = 1 token; items at the end are dropped
}
type Scope struct {
    Module  string // a module name, "order"
    Package string // a package and its subpackages, "com.shop.order"
    Type    string // a type, simple or qualified, "OrderService"
    File    string // a file or folder, "OrderService.java", "src/main/java/com/shop"
}
```

A list answer is `Result[T]`: `Items []T`, `Total int` (items that passed Scope, Kinds and Depth, before Limit
and MaxTokens), `Truncated bool` (Limit or MaxTokens dropped items). `Items` is `null` in JSON when nothing
passed.

A target names one method: `OrderService.pay`, `com.shop.OrderService.pay`, or an endpoint `POST /api/orders`
(exact "METHOD path" of a known endpoint; it names the handler). `ri_trace` also takes a type.

| Method | Returns | Scope | Kinds |
|---|---|---|---|
| `Modules(ctx, filter)` | `Result[Module]` | Module (name equal), Package (module's base package inside it), Type (the module that holds the type) | none |
| `Violations(ctx, filter)` | `Result[Violation]` | Module, as source or target; the other scope fields are not applied | `cycle`, `internal_access`, `not_allowed` |
| `Methods(ctx, filter)` | `Result[Method]` | all four (the method's type and file) | `method`, `constructor` |
| `Endpoints(ctx, filter)` | `Result[Endpoint]` | all four (the controller and its file) | HTTP methods `GET`, `POST`, ..., `ANY` |
| `Trace(ctx, target, callers, callees, filter)` | `TraceResult` | all four, applied to each step; a dropped step leaves a gap, levels stay | step kinds, see 3.5 |
| `Tests(ctx, target, filter)` | `Result[Test]` | all four, applied to the test class | `call`, `endpoint` |

The detail level decides which fields are filled; empty fields are left out of the JSON.

| Type | names | signatures adds | full adds |
|---|---|---|---|
| `Module` | `Name` | `BasePackage`, `Open`, `Dependencies []string`, `DependencyKinds map[string][]string` | `ExposedTypes []string` |
| `Violation` | `Kind`, `Source`, `Target` (empty for a cycle) | `Message` | nothing more |
| `Method` | `Type`, `Name` | `Kind`, `Parameters` (as written), `ReturnType` | `File`, `StartLine`, `EndLine` |
| `Endpoint` | `HTTPMethod`, `Path`, `Type` (controller), `Handler` | `Parameters`, `ReturnType` | `File`, `StartLine`, `EndLine` |
| `Step` | `Level`, `Kind`, `Type`, `Name` | `Through`, `Endpoint` | `CallLine`, `File`, `StartLine`, `EndLine` |
| `Test` | `Class`, `Method`, `Level` | `Via`, `Endpoint` | `File`, `StartLine`, `EndLine` |

```go
type TraceResult struct {
    Start     Step
    Callers   []Step // depth first; Level 1 are the direct callers
    Callees   []Step // depth first, source order; Level 1 are the direct calls
    Total     int    // steps that passed Scope and Kinds
    Truncated bool   // Limit or MaxTokens dropped steps, deepest level first, callees before callers
}
```

### 2.3 Errors

| Error | When | Tool text for the model |
|---|---|---|
| `ErrNotInitialized` | a question before `Initialize` | "the Repository Intelligence has not analyzed the project yet; this is a setup problem, not a problem of the call" |
| `ErrNotSupported` | the analyzer has no such capability (a monolith has no modules) | "<tool> is not available for this project's technology; use search_code and read_file instead" |
| `ErrUnknownModule` | `Scope.Module` names no module | "... ri_modules lists the module names" |
| `ErrNotFound` | no method, endpoint or type matches the target | "nothing matches "X". Give a method as "Type.method" ..., an endpoint as "POST /api/orders", or, for ri_trace, a type ...; ri_methods or ri_endpoints with a scope can find the right name" |
| `ErrAmbiguous` | several methods or types match | "... matches A.m, B.m. Give the qualified name, e.g. "com.shop.order.OrderService.place"" |
| `ErrInvalidFilter` | unknown detail; negative depth, limit, max_tokens, callers or callees | the error text |
| `ErrUnsupportedProject` | `Initialize`: no analyzer supports the project | the run starts without RI |

## 3. The six tools

`internal/tools/intelligence` offers the Query API as tools. Every tool takes the filter arguments; the first
four are common to all:

| Argument | Type | Meaning |
|---|---|---|
| `scope` | object `{module, package, type, file}` | see `Scope` |
| `limit` | integer >= 1 | most items |
| `detail` | `names` / `signatures` / `full` | default `full` |
| `max_tokens` | integer >= 100 | default 4000, at most 5000 (a larger value is clamped and a NOTE says so); one answer must fit one step's results |
| `kinds` | array of strings | only on the tools that have kinds |
| `depth` | integer >= 1 | only `ri_tests`; default 3 |
| `target` | string | `ri_trace`, `ri_tests`; required |
| `callers`, `callees` | integer >= 0 | `ri_trace`; default 0 |

Before every call the tool runs `Synchronize`: a changed project is analyzed again, so the answer shows the
coder's changes. The answer is one line of JSON followed by NOTE lines when something was cut
("the answer was cut: 3 of 44 items are shown. Narrow it with scope or kinds, ask for detail "names", fewer
levels, or raise max_tokens."), when `ri_tests` found nothing (3.6), or when `max_tokens` was clamped.

Capability: `ri_violations` has the capability `architecture`, the other five `repository_intelligence`. Roles
get tools by capability (section 4).

### 3.1 ri_modules

Lists the application modules: base package, the modules each one uses and how, and the types other modules
may use.

```
ri_modules {"scope":{"module":"review"},"detail":"signatures"}
{"Items":[{"Name":"review","BasePackage":"com.example.demo.review",
  "Dependencies":["catalog","excursionref","fulfilment","geography","iam","language","security","shared","transferref"],
  "DependencyKinds":{"catalog":["uses_component"],"excursionref":["uses_component"],"fulfilment":["uses_component"],
  "geography":["default"],"iam":["uses_component"],"language":["default"],"security":["default"],"shared":["default"],
  "transferref":["uses_component"]}}],"Total":1,"Truncated":false}
```

With `detail: full` the item also lists `ExposedTypes` (for catalog 70 qualified names, 4.8 kB). With
`detail: names` and no scope, the 31 modules of notjusttours are 670 characters.

Dependency kinds, as Spring Modulith names them: `uses_component` (a bean of the other module is injected),
`event_listener` (a listener method takes an event type of the other module), `entity` (a JPA entity of the
other module is used), `default` (any other use; left out when another kind applies).

### 3.2 ri_violations

Lists the broken architecture rules between modules. Kinds: `cycle`, `internal_access`, `not_allowed`.

```
ri_violations {}
{"Items":null,"Total":0,"Truncated":false}            -- the original notjusttours
{"Items":[{"Kind":"cycle","Source":"catalog","Message":"cycle between modules catalog, review, e.g. catalog -> review -> catalog"}],
 "Total":1,"Truncated":false}                           -- the Z1 seed
```

Messages: cycle `cycle between modules A, B, e.g. A -> B -> A` (one violation per group of modules that reach
each other, `Source` is the first module of the group, `Target` empty); internal access `module A uses N
internal type(s) of module B, e.g. com.x.b.internal.T`; not allowed `module A may only use [shared b::api], but
uses module C`.

In every RI condition an explicit `ri_violations` also triggers the engine's architecture check (section 5):
the tool's answer gets the lines "module rules since the run started: cyclic edges: R remaining, S resolved,
I introduced; other rules: ..." and the cycle groups now.

### 3.3 ri_methods

Lists the methods of the production code. Record accessors and Lombok methods are not listed (not written
code). Kinds: `method`, `constructor`.

```
ri_methods {"scope":{"type":"ExcursionSocialProofProvider"},"detail":"full"}
{"Items":[
 {"Type":"com.example.demo.catalog.internal.application.live.ExcursionSocialProofProvider","Name":"ExcursionSocialProofProvider",
  "Kind":"constructor","Parameters":"ObjectProvider<ExcursionRatingSource> ratings,\n            ObjectProvider<ExcursionBookingCountSource> bookings, SocialProofCurationRepository curations",
  "File":"src/main/java/com/example/demo/catalog/internal/application/live/ExcursionSocialProofProvider.java","StartLine":31,"EndLine":36},
 {"Type":"...ExcursionSocialProofProvider","Name":"bookingCounts","Kind":"method","Parameters":"UUID excursionId","ReturnType":"BookingCounts","File":"...","StartLine":39,"EndLine":44},
 {"Type":"...ExcursionSocialProofProvider","Name":"reviewStats","Kind":"method","Parameters":"UUID excursionId","ReturnType":"ReviewStats","File":"...","StartLine":47,"EndLine":58}],
 "Total":3,"Truncated":false}
```

### 3.4 ri_endpoints

Lists the HTTP endpoints with the handler method. Kinds: the HTTP method.

```
ri_endpoints {"scope":{"module":"catalog"},"kinds":["GET"],"limit":3}
{"Items":[{"HTTPMethod":"GET","Path":"/api/admin/catalog/channel-sources/{id}",
  "Type":"com.example.demo.catalog.internal.web.admin.ChannelSourceAdminController","Handler":"source",
  "Parameters":"@PathVariable UUID id","ReturnType":"ResponseEntity<?>",
  "File":"src/main/java/com/example/demo/catalog/internal/web/admin/ChannelSourceAdminController.java","StartLine":18,"EndLine":19}, ...],
 "Total":44,"Truncated":true}
NOTE: the answer was cut: 3 of 44 items are shown. ...
```

### 3.5 ri_trace

Follows a method or an endpoint: what it calls (`callees` levels down) and what calls it (`callers` levels
up). Interface calls show the implementations, published events show their listeners, library calls are
shown but not followed. With a type as target it lists every type that uses the type, tests included.

Step kinds:

| Kind | Direction | Meaning |
|---|---|---|
| `start` | - | the method the trace starts at; `Endpoint` set when it handles HTTP |
| `call` | down | a project method that is called; `CallLine` is the line of the call in the step above |
| `implementation` | down | the implementation of an interface (or overridden) method that was called; same level as the call |
| `event` | down | an event created next to `publishEvent`/`registerEvent`, when some listener handles it; `Type` is the event type |
| `listener` | down | a method that handles that event (`@EventListener`, `@TransactionalEventListener`, `@ApplicationModuleListener`), also a listener of a supertype of the event |
| `library` | down | a method of a library type, e.g. `JpaRepository.save` or `JdbcTemplate.query`; shown, not followed; no file |
| `generated` | down | a record accessor or a Lombok method; no file |
| `caller` | up | a method that calls the step below; `Through` names the interface or supertype the call is written against |
| `publisher` | up | a method that publishes the event the listener below handles; `Through` is the event type |
| `framework` | up | the framework calls the step below: `@Scheduled(...)`, `@KafkaListener`, `@Bean`, `@PostConstruct`, `CommandLineRunner.run`, `OncePerRequestFilter.doFilterInternal`, ... |
| `type` / `uses` / `test` | type target | the start type; a production type that uses it; a test class that uses it; `CallLine` is the first use (usually the import) |

```
ri_trace {"target":"ExcursionSocialProofProvider.reviewStats","callers":2,"detail":"signatures"}
{"Start":{"Kind":"start","Type":"...ExcursionSocialProofProvider","Name":"reviewStats"},
 "Callers":[{"Level":1,"Kind":"caller","Type":"...LiveExcursionFactory","Name":"socialProofFor"},
            {"Level":2,"Kind":"caller","Type":"...LiveExcursionFactory","Name":"create"},
            {"Level":2,"Kind":"caller","Type":"...usecases.live.RecalculateUseCase","Name":"publish"}],
 "Total":3,"Truncated":false}

ri_trace {"target":"SeedExcursionReviewsUseCase.execute","callees":2,"kinds":["event","listener"],"detail":"signatures"}
{"Start":{"Kind":"start","Type":"com.example.demo.review.internal.application.SeedExcursionReviewsUseCase","Name":"execute"},
 "Callees":[{"Level":1,"Kind":"event","Type":"com.example.demo.catalog.ExcursionRatingSource.Changed","Name":"ExcursionRatingSource.Changed"},
            {"Level":1,"Kind":"listener","Type":"...listeners.live.LiveExcursionListener","Name":"on"}],
 "Total":2,"Truncated":false}

ri_trace {"target":"ExcursionSocialProofProvider"}
{"Start":{"Kind":"type","Type":"...ExcursionSocialProofProvider"},
 "Callers":[{"Level":1,"Kind":"uses","Type":"...LiveExcursionFactory","CallLine":21,"File":"src/main/java/.../LiveExcursionFactory.java"}],
 "Total":1,"Truncated":false}
```

An endpoint trace (`GET /api/public/live-excursions/{slug}`, callees 2) starts at
`LiveExcursionStorefrontController.details` and has 27 steps: calls into `LiveExcursionQueries.getBySlug`,
the jOOQ repository, the mapper, and `generated` record accessors.

Truncation drops one step at a time from the deepest level, callees first, so the rest stays connected to
the start. A visited method is expanded once; a call names a method but not its overload, so every method
with that name is followed, except listeners, which are known exactly.

### 3.6 ri_tests

Lists the tests that reach a method or an endpoint, nearest first. Level 1 calls it directly (or, through an
HTTP request, is the endpoint's handler); `Via` is `call` or `endpoint`. Default depth 3 (tests that reach
the code directly or through one or two classes); the index follows every test up to 5 calls deep
(`MaxTestLevel`), so a larger depth finds tests further away.

```
ri_tests {"target":"GET /api/public/live-excursions/{slug}","limit":5}
{"Items":[{"Class":"com.example.demo.catalog.ExcursionEditControllerTest","Method":"storefrontDetailMergesAssignedAndCustomInfoItems",
  "Level":1,"Via":"endpoint","Endpoint":"GET /api/public/live-excursions/{slug}",
  "File":"src/test/java/com/example/demo/catalog/ExcursionEditControllerTest.java","StartLine":554,"EndLine":599}, ...],
 "Total":5,"Truncated":false}
```

An empty answer gets a NOTE so the model does not search by hand: "no test reaches X. The Repository
Intelligence followed every test of the project up to 5 calls deep, also through other classes and through
HTTP requests to the endpoints; a test that only mocks or names the code does not reach it. ... Plan a new
test if the change needs one." With a scope, kinds or depth set: "no test within this filter reaches X. Ask
again without scope, kinds and depth ...".

## 4. Who gets what, per condition

Roles get tools by capability; the role instructions never name the RI tools, so both conditions run the same
prompts and differ only in the tools.

| Condition (`-mode`, `-gate`) | Manager | Coder | Tester | Engine |
|---|---|---|---|---|
| `baseline` | read tools only; no prepared context | read, write, execute | read, execute | no gate; the evaluation still compares violations before and after when the RI supports the project |
| `ri_manager` | prepared context with questions + all six `ri_` tools | read, write, execute | read, execute | gate baseline taken; an explicit `ri_violations` is answered with the numbers since run start |
| `ri_manager` + `-gate` | as above | + `ri_violations` (its description says the engine checks after every write) | read, execute | check after every successful `apply_patch`, `move_file`, `delete_file` |
| `repository_intelligence` (not used in the Z experiments) | as above | all six tools + prepared context | all six tools + prepared context | as `ri_manager` |

The manager's architecture query and the gate are the same check (section 5); only the wording differs.

## 5. Gate and evaluation

`intelligence.Gate{Repo, Before}` works on two RI questions: `Modules` (detail signatures, for the dependency
graph and the open flag) and `Violations` (detail full).

```go
type Snapshot struct {
    Edges  []string // cyclic edges "a → b": a dependency whose target reaches the source; open modules skipped
    Rules  []string // the other broken rules, "kind: source → target"
    Groups []string // the cycle messages verbatim
    Lines  []string // every violation as one line: "kind: source → target: message" / "cycle: source: message"
}
func (g Gate) Snapshot(ctx) (Snapshot, error)         // Synchronize, then the four lists, sorted
func (g Gate) Violations(ctx) ([]string, error)       // Snapshot(ctx).Lines; the evaluation's lists
func (g Gate) Check(ctx) (tools.GateResult, error)    // now against Before

type GateResult struct { Violations, Groups []string; Edges, Rules GateDiff }
type GateDiff   struct { Remaining, Resolved int; Introduced []string }
```

Units are compared by identity (an edge `a → b`, a rule `kind: a → b`), never by message, because a message
changes when a group shrinks or the example type changes. `Before` is taken once at run start, so a violation
the first coder introduced is still "introduced" for the coder of the repair.

Text after a write (gate condition):

```
module rules: cyclic edges: 0 remaining, 2 resolved, 1 introduced; other rules: 0 remaining, 0 resolved, 0 introduced
introduced by your change:
- cyclic edge review → catalog
cycle groups now:
- cycle between modules catalog, review, e.g. catalog -> review -> catalog

fix it before you go on.
```

Text for an explicit `ri_violations` (any role, every RI condition): the same numbers with the label "module
rules since the run started", "introduced since the run started:", the groups, and no order to fix.

A failed check never fails the write; the line says "module rules: check failed (...)". Every check is
written to the trace (`architecture_check`, kind `gate` or `query`) and to `architecture.md`.

Evaluation (`internal/evaluation`): `ViolationsBefore` and `ViolationsAfter` are the counts of
`Gate.Violations` lines at run start and after the run, `ViolationsAfterList` the lines, `NewViolations` the
lines after that were not there before. `ArchitectureChecked` is false when the RI does not support the
project.

## 6. The Java / Spring analyzer

Analyzer order in `New`: `java-spring-modulith`, `java-spring-boot`, then the Go analyzers. The Spring
Modulith analyzer has every capability (modules, dependencies, exposed types, violations, endpoints, traces,
tests); the Spring Boot monolith analyzer only endpoints, traces and tests (`ri_modules` and `ri_violations`
answer `ErrNotSupported`).

### 6.1 Detection (`Supports`)

Spring Boot: the build file (pom.xml or build.gradle) inherits `spring-boot-starter-parent`, depends on a
`org.springframework.boot` artifact, or applies the Spring Boot plugin. Spring Modulith: a dependency of the
group `org.springframework.modulith` (the BOM alone is not enough) and at least one module found by the
detection strategy. Exactly one `@SpringBootApplication` class must exist; its package is the base package.

### 6.2 Reading the sources

`sources.Read` parses every `.java` file under the main source roots into `syntax.File` (package, package
annotations, imports, types with modifiers, annotations, supertypes, methods with parameters, return type,
calls, lambdas, fields, record components, and every capitalized name used in the code). Tests are read on
the first question that needs them. The parser is the project's own; it does not compile.

### 6.3 Modules (`discovery`)

Strategy from `spring.modulith.detection-strategy` in `application.properties` / `application.yml` of the main
resources (profile-specific files and environment variables are not read):

- `direct-sub-packages` (default): every direct subpackage of the base package with Java files is a module;
  the name is the subpackage, `com.shop.sales.order` becomes `sales.order`.
- `explicitly-annotated`: every package below the base package whose `package-info.java` carries
  `@ApplicationModule` (or jMolecules `@Module`).
- a custom strategy class cannot be run: the default is used and a warning says so.

`@ApplicationModule` in the module's own `package-info.java` sets `id`, `displayName`, `type = OPEN` (Open),
and `allowedDependencies` (DependenciesRestricted; an empty list means no dependency at all). A file belongs
to the module with the longest base package that contains its package. Nested modules are not supported.

### 6.4 Exposed types (`exposed`)

Spring Modulith's rules: the public types of the module's base package; the public types of every package
whose `package-info.java` carries `@NamedInterface` (name from `value`/`name`, else the last package part;
referred to as `order::api`); every public type of an open module. A nested type is public only when every
enclosing type is public (types nested in an interface or annotation count as public).

### 6.5 Dependencies (`dependencies`, `kinds`)

A module depends on another when one of its files

- imports a type of the other module (`import`, `import static`, wildcard: the package);
- writes a type of the other module with its full name without import (a field, a parameter, a type
  argument, a listener parameter; new in v2.7.0);
- calls a method whose resolved target type lies in the other module without naming it
  (`order.getStatus().name()`, `Role.builder()...build()`), as Spring Modulith sees it in the bytecode.

Each dependency keeps its references (file, line, type) and gets its kinds: `entity` when the used type is a
`@Entity`; `uses_component` when a Spring component (stereotype annotation, also the project's own
annotations that carry one, a class with a listener method, or a `@Bean` return type) gets the type injected
through its only or `@Autowired` constructor (Lombok and record constructors included), an injected field, or
an `@Autowired` method; `event_listener` when a listener method's parameter is a type of the other module;
`default` otherwise, left out when another kind applies.

### 6.6 Violations (`violations`)

The three rules Spring Modulith verifies, in this order: cycles first, then per module and dependency internal
access and allowed dependencies.

- `cycle`: modules that reach each other by following dependencies form one group; one violation per group
  with the shortest example path. Open modules are left out, as in Spring Modulith.
- `internal_access`: a reference to a type the target does not expose (not in its base package, not in a
  named interface, module not open; a wildcard import of an internal package counts).
- `not_allowed`: the source declares `allowedDependencies` and a reference is not covered by an entry:
  `order` (the module's own API), `order::api` (one named interface), `order::*` (every named interface).

### 6.7 Endpoints (`endpoints`)

Classes annotated `@RestController` or `@Controller`; methods with `@GetMapping`, `@PostMapping`,
`@PutMapping`, `@DeleteMapping`, `@PatchMapping`, or `@RequestMapping` (`method = ...`, else `ANY`). A class
`@RequestMapping` is the prefix. Paths may use constants (`AuditPaths.PUSH`, `BASE + "/{id}"`) and
`${...}` placeholders resolved from the properties files. Mappings declared on an interface the controller
implements are not supported.

### 6.8 Traces and tests (`trace`, `testlinks`, `events`)

The call graph resolves receivers, lambdas, stream element types, overloads, library return types and
overriding methods from the parsed files. Listeners are methods with `@EventListener`,
`@TransactionalEventListener` or `@ApplicationModuleListener`; publishers are methods that call
`publishEvent` or `registerEvent`, the event being the object created next to the call.

Tests are methods with `@Test`, `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory` or `@TestTemplate`.
Each is followed through its calls up to 5 levels; an HTTP request in a test (`get`, `post`, `put`, `delete`,
`patch`, `getForEntity`, `postForObject`, `exchange`, `uri`, ... with a literal or constant URL) reaches the
matching endpoint's handler at the same level, `Via: endpoint`. A test that mocks or only names the code
does not reach it.

Type users (`UsersOf`) come from the type references of production and test files: imports, same-package
use, and fully qualified names.

### 6.9 Warnings (`InitResult.Warnings`)

- a custom detection strategy class; the default strategy is used instead;
- `explicitly-annotated`: how many modules are checked, and how many modules and violations the default
  strategy would find (a project that switched its checks off still shows its real state);
- a Spring Modulith version newer than 2.1.x (the rules were checked against 1.3.1, 2.0.5, 2.0.6, 2.1.1);
- a project that depends on Spring Modulith but defines no modules, analyzed as a monolith.

### 6.10 Known limits

No JVM, so: a custom detection strategy, reflection, and a test that reaches code through a server started
outside the test are not seen. Profile-specific configuration files and environment variables are not read.
Nested modules and controller mappings on interfaces are not supported. A type target with the same simple
name in two modules must be given qualified. The snapshot id is the time of the analysis, not a content hash.

## 7. Prepared context (`taskcontext`)

Built for the manager at the start of planning and of every repair (the RI is synchronized first, so a
context after a coder's change sees it). Pipeline:

```
task text -> candidate types -> their modules -> the modules around them and what those expose
          -> violations there -> tests of the named code -> files and lines -> budget
```

Candidates and ranking: types named in the task (`ReviewQueries`, also `ReviewQueries.java`), rank 1; types
found by a named method (`Type.method`, or a camelCase method name when no type is named), by a test class
name (`OrderServiceTest` points at `OrderService`), or by an endpoint (`POST /api/orders`), rank 2; types
whose name contains a keyword of the task, rank 3, at most 4 per keyword. Modules: those holding the types
and those named in the task, then the modules they use and the modules that use them (neighbors).
Violations: those whose source or target is one of the task's own modules. Tests: `Tests` with depth 2 for
every named method or endpoint (at most 20 targets), else for every method of the rank-1 types; nearest first.

Budget (`DefaultBudget`): 2000 tokens, 6 modules, 8 types, 10 tests, 12 methods per type, 10 exposed types
per module. When the rendered text is too big, items go in this order: keyword types, methods beyond three
per type, violations, tests, neighbor modules, further modules, further types. `Dropped` counts them; the
text ends with "(N more items did not fit; the repository tools find them.)".

Rendered form (manager, a Z1-like task on the original notjusttours: 2255 tokens, 4 types, 6 modules,
0 violations, 10 tests, 48 left out):

```
Prepared by the Repository Intelligence from the analyzed repository (snapshot 20261121-153236.749). It names
the code the task is about; read the code yourself, and search further when something is missing.

Types:
- com.example.demo.review.ReviewQueries: named in the task
  module review, src/main/java/com/example/demo/review/ReviewQueries.java
  statsForExcursion(UUID excursionId) ReviewStats: lines 23-23
  ...
Modules as they are now:
- review (com.example.demo.review): holds ReviewQueries
  uses: catalog (uses_component), excursionref (uses_component), ...; used by: none
  other modules can use now: ReviewEvent, ReviewEvent.Opened, ReviewException, ..., and 10 more
...
No broken architecture rules in these modules.

Tests that reach this code, nearest first:
- com.example.demo.review.internal.queries.ReviewQueriesIntegrationTest#excursionAggregateCounts...: reaches ReviewQueries.statsForExcursion directly; src/test/java/...:97
- com.example.demo.review.internal.web.ReviewWebIntegrationTest#testimonialsServe...: reaches ReviewQueries.myReviews, 2 calls away, through GET /api/customer/reviews; ...:479

(48 more items did not fit; the repository tools find them.)

Ask the Repository Intelligence (the ri_ tools) what this context does not show; one call answers what would
take many searches and reads:
- who calls X.m, in every module and through interfaces and events: ri_trace {"target": "X.m", "callers": 2}
- which tests reach X.m, for the tester: ri_tests {"target": "X.m"}
- which types and tests use ReviewQueries, the files to update when it moves or changes: ri_trace {"target": "ReviewQueries"}
- which modules the change touches, and which types each module may use from the others: ri_modules {"detail": "full"}
- which architecture rules are broken now: ri_violations {}
```

The questions name at most 3 methods (a method counts when the task names its type and its name) and at most
3 types. In a run on the seeded project the block "Broken architecture rules in these modules" lists the
cycle as `kind: source -> target: message` lines.

What the context is not: a source dump, and not a fence. The manager reads the code itself and may search.
The prepared context is recorded in the trace with its token size, dropped count and snapshot id.

## 8. One RI use in a run, in order

1. `agentic-se` starts: `Initialize` (about 1 s on notjusttours), then `Gate.Snapshot` as the run's baseline
   (`ViolationsBefore`).
2. Planning: `RepositoryContext.Prepare` runs `Synchronize`, `taskcontext.Build`, `Render`, `Questions`; the
   text goes into the manager's first message.
3. The manager calls `ri_` tools; each call synchronizes first and answers JSON plus NOTE lines; each
   `ri_violations` also records an `architecture_check` of kind `query`.
4. The coder writes with `apply_patch`: the tool calls `FilesChanged`; with `-gate` the engine runs
   `Gate.Check` and appends the gate text to the tool's answer (`architecture_check` of kind `gate`).
5. Repair rounds rebuild the manager's context on the changed project.
6. Evaluation: `Gate.Violations` after the run; `NewViolations` are the lines not in the baseline.
