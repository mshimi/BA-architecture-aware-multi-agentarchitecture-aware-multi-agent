# Repository Intelligence: architecture

The Repository Intelligence (RI) reads a project once and answers questions about it:
- modules and their dependencies,
- broken architecture rules (violations),
- methods and endpoints,
- traces (who calls whom),
- the tests that reach a method.

It knows Java with Spring Boot and Spring Modulith, and Go.

This file is the map of the code: what each folder does, its public entry, and which folder may use which.

## 1. The rules

1. **Only the API is public.**
   - Code outside `internal/repositoryintelligence` may use only:
     - the root package (`repositoryintelligence.New` and the API types),
     - `taskcontext`.
   - Everything else is under `internal/`. The Go compiler refuses an import of it from outside this folder.
2. **Folders by role.**
   - Each folder does one job: reading build files, parsing, the call graph, endpoints, traces, …
   - A folder's helpers are lowercase, so other folders cannot use them.
3. **One public function per file.**
   - Each file holds one exported function or method, plus the private helpers only it needs.
   - The file is named after the function: `find.go` holds `Find`, `testsfor.go` holds `TestsFor`.
   - Exported data types are in `types.go`, or next to their constructor (e.g. `Code` in `code.go`).
   - Helpers that several files of a folder share have a file of their own, named after their topic, e.g. `patterns.go` or `cycles.go`.
4. **Imports go one way:** from the analyzer down to the language folders, never back up. See [section 4](#4-import-direction).
5. **Every folder has a `doc.go`** that says what it does.

Exceptions:
- **Model views:** the small view types that show an analyzer's result through the `model` interfaces keep several one-line methods per file:
  - `knowledge.go`, `moduleview.go`, `dependencyview.go`, `violationview.go`
  - These are private types; nothing outside their folder can call them.
- **Two analysis cores** are one folder each, because their parts call each other:
  - `java/callgraph` (call resolution, lambdas, overloads, library types)
  - `golang/flow` (call graph and value flow)

  They follow the one-function-per-file rule inside.

## 2. How a question is answered

```
caller (agent tool, cmd)                       public
   │  repositoryintelligence.New(path)
   │  Initialize ──► engine picks the first analyzer that Supports the project:
   │                 springmodulith → springboot → gomodules → gohttp
   │                 analyzer.Analyze ──► model.Knowledge (kept in the engine)
   │  FilesChanged ──► the knowledge is stale (a tool wrote, moved or deleted a file)
   │  Synchronize ──► stale: Analyze again, the same way; fresh: nothing
   │  Modules / Violations / Methods / Endpoints / Trace / Tests
   ▼                 engine: check, filter, budget ──► Knowledge ──► API types
taskcontext.Build, taskcontext.Questions         public
   use only the API above and render a compact context for an agent
```

The engine guards its knowledge with one read-write lock: questions from parallel tasks read, an
analysis writes, so a question never sees half-replaced knowledge and waits while the project is
analyzed again.

- **`model` is the contract between the engine and the analyzers.**
  - An analyzer implements `model.Analyzer`: `Name`, `Supports`, `Capabilities`, `Analyze`, `Verify`.
  - It returns a `model.Knowledge`: modules, violations, warnings, methods, endpoints, trace, tests.
  - Optionally, the knowledge is also a `model.TypeUsers` (`FindTypes`, `UsersOf`): "who uses this type?", tests included. So far only Java has it (`springboot.Code`, from `references.Find` over the production and test sources). The engine asks for it with a type assertion when the target of `Trace` is no method: the answer is a `TraceResult` with the type as the start (kind `type`) and its users as level-1 callers (kind `uses`, or `test` for test classes).
  - The engine never sees Java or Go types.
- **The order of the analyzers matters.**
  - A Spring Boot project with application modules is a modulith. Without modules it falls through to the Spring Boot (monolith) analyzer.
  - The same holds for Go: `gomodules` first, then `gohttp`.

## 3. Folder map

### Root: `internal/repositoryintelligence/`

| File | What it holds |
|---|---|
| `api.go`, `models.go`, `query_models.go` | the public API: `RepositoryIntelligence`, `Lifecycle`, `Query`, and their types |
| `errors.go` | the errors of the API |
| `engine.go` | `New`, the list of analyzers |
| `initialize.go`, `fileschanged.go`, `synchronize.go`, `status.go` | the lifecycle, one method per file |
| `modules.go`, `violations.go`, `methods.go`, `endpoints.go`, `trace.go`, `tests.go` | the questions, one method per file |
| `prepare.go`, `scope.go`, `budget.go` | checks before a question, the filter scope, the size budget |
| `taskcontext/` | `Build`, `Render`, `Questions`: the TaskContext for an agent (public) |

### Shared: `internal/`

| Folder | What it does | Public entry |
|---|---|---|
| `model` | the contract between engine and analyzers | interfaces and types only |
| `httppath` | matches a request URL with an endpoint path (`{id}`, `:id`, `*`) | `Matches`, `Segments`, `IsVariable` |
| `testsupport` | for tests only: the sample projects with their pinned commits, two small projects that always exist, an order-free JSON form | `SamplePath`, `SampleNames`, `WriteProject`, `JavaShop`, `GoShop`, `CanonicalJSON` |

### Java: `internal/java/`

The language:

| Folder | What it does | Public entry |
|---|---|---|
| `build` | project layout from `pom.xml` / `build.gradle` | `ReadProject` |
| `sources` | parses every `.java` file of a project | `Read`, `ReadTests` |
| `parser` | source text → `syntax.File` | `ReadFile`, `Parse` |
| `syntax` | the parsed model: File, Type, Method, Field, Call, Annotation, Param, Import | `Params`, `ParseParams`, `Values`, `RawValues`, `FindAnnotation`, `IsPackageInfo`, … |
| `lexical` | pure text helpers | `IsIdentifier`, `SplitTopLevel`, `LastPart`, `EndOfQuoted`, … |
| `naming` | resolves a written type name to its qualified name | `Resolve`, `Qualify` |
| `references` | which project type uses which other project type | `Find` |
| `callgraph` | resolves calls to the methods they reach | `New`, one method per file (`Resolve`, `ResolveType`, `Overriders`, …) |

Spring Boot, `internal/java/springboot/`:

| Folder | What it does | Public entry |
|---|---|---|
| (root) | the monolith analyzer; `Code` answers the code questions for every Spring Boot project, also "who uses this type?" | `New`, `NewCode`, `Code.FindTypes`, `Code.UsersOf` |
| `detect` | the `@SpringBootApplication` class | `Detect`, `UsesSpringBoot`, `UsesSpringModulith` |
| `properties` | `application.properties` / `.yml`, `${...}` placeholders | `Read`, `Lookup`, `Resolve`, `ValueInProperties`, `ValueInYAML`, `PlaceholderPattern` |
| `expressions` | constants and string concatenation in Java code | `ConstantValue`, `SplitConcatenation`, `SplitArguments` |
| `endpoints` | controllers and their HTTP mappings | `Find`, `Resolve`, `Matches` |
| `events` | event listeners and publishers | `Listeners`, `IsListener`, `Publishes`, `SortRefs` |
| `trace` | follows a method to its callers and callees | `New`, `Trace`, `FindMethods`, `TraceEndpoint` |
| `testlinks` | which tests reach a method | `New`, `TestsFor`, `Tests` |

Spring Modulith, `internal/java/springmodulith/`:

| Folder | What it does | Public entry |
|---|---|---|
| (root) | the modulith analyzer and its model views | `New` |
| `config` | the project, Spring Modulith version, detection strategy | `Detect`, `EffectiveStrategy` |
| `discovery` | finds the modules and fills them in | `Read`, `BasePackages` |
| `exposed` | exposed types and named interfaces | `Add` |
| `dependencies` | imports and calls across module boundaries | `Add` |
| `kinds` | uses_component / event_listener / entity / default | `Add` |
| `violations` | cycles, internal access, dependencies not allowed | `Find` |
| `appmodule` | the shared types: `Module`, `Dependency`, `Reference`, `NamedInterface` | `Of` |
| `fixtures` | test helpers (only tests import it) | `WriteFile`, `ProjectWithPom`, `Parse` |

### Go: `internal/golang/`

The language:

| Folder | What it does | Public entry |
|---|---|---|
| `gomod` | `go.mod`, `go.work` and the Go files of a project | `Read`, `ModOf` |
| `loader` | parses and type-checks the packages, with build constraints | `Load`, `Funcs`, `Types`, `IsMock`, … |
| `flow` | the call graph and the value flow (functions and strings an expression can hold) | `New`, `NewValues`, `Bind`, `FuncID`, `SplitID`, … one per file |

HTTP and RPC APIs, `internal/golang/gohttp/`:

| Folder | What it does | Public entry |
|---|---|---|
| (root) | the Go API analyzer; `Code` answers the code questions | `New`, `NewCode`, `Load` |
| `endpoints` | routes of net/http, Gin, Echo, chi, gorilla; gRPC, grpc-gateway, JSON-RPC | `Find`, `Routes` |
| `trace` | follows a function to its callers and callees | `New`, `Trace`, `FindFuncs` |
| `testlinks` | which tests reach a function, by calls, mocks or requests | `New`, `TestsFor`, `Tests`, … |
| `fixtures` | test helpers (only tests import it) | `LoadGraph`, `RPCProject` |

Modules, `internal/golang/gomodules/`:

| Folder | What it does | Public entry |
|---|---|---|
| (root) | the Go modules analyzer (a module is a folder with its own `internal/`) | `New` |
| `discovery` | the modules and the dependencies between them | `Read`, `ModuleDirs`, `InsideInternal` |
| `violations` | cycles and imports of another module's internals | `Find` |

## 4. Import direction

Arrows mean "imports". There is no arrow back up, and the Go compiler rejects any cycle.

```
repositoryintelligence (engine) ──► model
   ├─► java/springmodulith ──► java/springboot ──► java language folders
   ├─► java/springboot
   ├─► golang/gomodules ──► golang/gohttp ──► golang language folders
   └─► golang/gohttp
taskcontext ──► repositoryintelligence (the public API only)

Java language:  sources ──► parser ──► naming ──► syntax ──► lexical
                callgraph ──► naming, syntax, lexical
                references ──► naming, syntax
                build (imports nothing of the RI)
Go language:    flow ──► loader ──► gomod
Shared:         httppath (used by the endpoints and testlinks folders of both languages)
```

Inside a framework, the root ties the folders together. The folders use each other in one direction:
- **springboot:**
  - `testlinks` → `endpoints`, `events`, `expressions`
  - `trace` → `endpoints`, `events`
  - `endpoints` → `properties`, `expressions`
- **springmodulith:**
  - `discovery` → `config`, `exposed`, `dependencies` → `kinds` → `appmodule`
  - `violations` → `appmodule`
- **gohttp:** `testlinks`, `trace` → `endpoints`
- **gomodules:** `violations` → `discovery`

## 5. Where to change what

- **A new language or framework:**
  - Add a folder under `internal/` (or under `internal/java/` or `internal/golang/` for a framework).
  - Implement `model.Analyzer`.
  - Add it to `defaultAnalyzers` in `engine.go`, before the more general analyzers.
- **A new question for the agents:**
  - Add a method to `Query` in `api.go`, with its types in `query_models.go`.
  - Write it in its own file in the root.
  - If the analyzers must supply new facts, add a method to `model.Knowledge`.
- **A new Spring rule:**
  - module rules: `springmodulith/violations`
  - dependency kinds: `springmodulith/kinds`
  - listener annotations: `springboot/events`, shared by the trace and the kinds
- **Known gaps:** see the `OPEN-ISSUES.md` files in `internal/java/`, `internal/java/springboot/` and `internal/java/springmodulith/`.

## 6. How it is checked

- **Unit tests:** every folder has tests next to its code. Tests that need several folders use the `fixtures` folder of their framework.
- **Regression tests against goldens:**
  - `springmodulith/regression_test.go` runs the analyzer on the three Modulith samples; `gomodules/regression_test.go` runs it on the six Go samples.
  - Both compare every result file with a saved baseline ("golden" files, next to the cloned samples), so any change in the output shows up.
- **Sample tests:** `sample_test.go` and `springmodulith/github_samples_test.go` run the analysis on the sample projects. All sample tests find the samples through `testsupport.SamplePath`:
  - A missing sample skips the test, or fails it with `RI_SAMPLES=require`.
  - A sample at another commit, or with changed files, always fails.
- **Determinism:**
  - `determinism_test.go` (root) analyzes each project twice and compares every API answer byte for byte.
  - The two `fileorder_test.go` (springmodulith, gomodules) check that the answers do not depend on the order of the input files.
- **The test plan** with the next steps is in [TEST-PLAN.md](TEST-PLAN.md).
