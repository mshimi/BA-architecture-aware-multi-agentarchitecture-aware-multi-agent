# Repository Intelligence: deterministic tests (proposal)

State: 2026-10-09. A proposal. **Done:** P6 and P4 (see [section 5](#5-done)); the rest is open.

**Goal:** tests that prove the RI gives the *right* answers, give the same result on every run and every machine, and need no LLM, no network and no running Java. They extend the tests that already exist; see [ARCHITECTURE.md](ARCHITECTURE.md) for the folders.

## 1. Where the tests stand today

- **Coverage is high:**
  - 94.2% of the RI's statements run in some test (all RI tests together, `-coverpkg`).
  - Lowest folders: `golang/gomodules` root 64%, `golang/gohttp` root 79%, `java/sources` 83%.
- **But coverage only says that code ran, not that its answer is right.** The gaps that matter:

| Gap | Why it matters |
|---|---|
| **Violations were never checked against a real violation** (OPEN-ISSUES M1). All sample projects have 0 violations, so "0 = 0" is the only confirmed answer. | Violations are what the agents repair (task categories E and F). |
| ~~**14 tests skip when a sample project is not on disk**~~ (done, P6) | On another machine, or in CI, the strongest tests silently do nothing. |
| ~~**No test checks determinism**~~ (done, P4) | The experiment compares runs; the same project must always give the same context. |
| **No in-repo test projects.** Fixtures are small inline maps or the external samples. | Mid-size cases (several modules, events, named interfaces, a violation) are not covered at all without the samples. |
| **The oracle comparisons (javap, Spring Modulith, `go` toolchain) were one-off runs** in a scratch folder. | A regression in call edges or endpoints is only caught where a golden happens to cover it. |
| **The public API has no golden test.** The byte-for-byte check of the refactoring (`golden.sh`) lives in the scratch folder only. | Filters, detail levels and budgets could change without any test noticing. |

## 2. Rules for every new test

1. **No external state:**
   - Inputs are files in `testdata/` folders of the repository, or created in `t.TempDir()`.
   - No network, no LLM, no clock (snapshot IDs and durations are left out of every comparison).
2. **No Java and no Maven when the test runs.** Expected answers that need Java are produced once by an oracle in a scratch folder, reviewed, and stored as JSON in `testdata/`.
3. **Exact comparison:** sorted lists, JSON compared field by field, a readable diff on failure.
4. **Known gaps are data, not tolerance.**
   - A comparison with an oracle lists the known misses in `testdata/.../known-gaps.json`, with the OPEN-ISSUES number.
   - The test fails on a new miss *and* on a gap that was fixed but is still listed.
5. **Goldens are updated only on purpose**, with `go test ... -update`, and the diff is reviewed.

## 3. Proposed tests, by priority

### P1: Violation fixtures checked by Spring Modulith (closes M1)

- **What:** small Java projects in `internal/java/springmodulith/testdata/violations/`, one per rule:

  | Project | Breaks |
  |---|---|
  | `cycle` | order → payment → order |
  | `internal-access` | another module uses `order.internal.OrderRepository` |
  | `not-allowed` | `@ApplicationModule(allowedDependencies = "shared")`, but the module uses `inventory` |
  | `named-interface` | a dependency to `order::api` while the type is outside that named interface |
  | `open-module` | the same access as `internal-access`, but the target module is `OPEN`: no violation |
  | `explicitly-annotated` | the strategy hides a cycle that the default strategy shows (checks the warning) |
  | `clean` | all rules kept: no violation |

- **Expected answers:**
  - Run Spring Modulith's `ApplicationModules.of(...).detectViolations()` once on each project, in the scratch folder, like the existing oracle.
  - Store kind, source module, target module and types as `expected.json` next to the project.
- **Test:** `violations/oracle_test.go` analyzes each project and compares exactly.
- **Deterministic because:** the expected files are in the repository; Java runs only when the fixtures are made.
- **Effort:** medium. The fixtures are small; the oracle runner exists.

### P2: Go module violations checked by the Go compiler

- **What:** small Go projects in `internal/golang/gomodules/testdata/` with a cycle and with an import of another module's `internal/` package.
- **Expected answers:**
  - The Go compiler is the oracle for internal access: `go build` refuses the import with "use of internal package … not allowed".
  - Store the compiler message and the expected `violations` JSON.
  - A test that is allowed to run `go` checks the compiler message (the tests already run Go).
  - The main test compares the RI's violations with `expected.json`.
- **Effort:** small.

### P3: Benchmark ground truth: setup patch → violation, solution patch → no violation

- **What:**
  - For each benchmark task with a setup patch (E1, E2, F1, F2), apply the setup patch to the pinned spring-modular-monolith clone.
  - Check that the RI reports exactly the violation the task is about (kind, modules, type).
  - Then apply the reference solution and check that it is gone and no new violation appeared.
  - For the other tasks (A–D), check that the solution adds no violation and moves exactly the types the task names (e.g. D1: the order events are in the new named interface).
- **Why:** this ties the RI to the experiment. A wrong RI answer here would distort the comparison between the two modes.
- **Deterministic because:** the clone is pinned (commit `2933f5f`) and the patches are in `benchmark/tasks/`. Needs git and the clone; when the clone is missing the test fails in "require" mode (see P6).
- **Effort:** small to medium. `internal/benchmark` can already prepare a task.

### P4: Determinism tests

1. **Run twice:** analyze the same project twice and compare every answer as JSON (modules, violations, methods, endpoints, traces, tests, TaskContext).
2. **Reverse the file order:**
   - Give the analyzers the parsed files in reverse order:
     - `discovery.Read` and `violations.Find` for Spring Modulith,
     - `trace.New` and `testlinks.New` for Spring Boot,
     - the same steps for Go.
   - Compare the results. This catches a missing sort.
3. **Path separators:** the same project with Windows paths (`\`) and with `/` gives the same `File` fields (relative to the project root, with forward slashes; the test checks that this holds everywhere).
4. **Budgets:** a cut result (`Truncated`) keeps the same first items in every run.

- **Where:** one `determinism_test.go` per analyzer root, and one in the RI root on an in-repo project (P5).
- **Effort:** small.

### P5: An in-repo reference project per technology, with a public API golden

- **What:**
  - **Java:** a mid-size Spring Modulith project in `internal/repositoryintelligence/testdata/shop-modulith/`, about 4 modules and 40 classes. It has:
    - REST controllers with class and method mappings and placeholders,
    - an event with two listeners, one `@ApplicationModuleListener`,
    - a named interface, an `OPEN` module,
    - lambdas and streams, an interface with two implementations, an overload,
    - JUnit tests with MockMvc and with direct calls.
  - **Go:** the same for a Go backend: chi or Gin routes, a gRPC service, a module with `internal/`, table tests with a fake.
- **Test:** `api_golden_test.go` in the RI root asks the public API every question and stores the answers as golden JSON:
  - every question with each detail level,
  - each filter scope (module, package, type, file),
  - a budget that cuts,
  - every error (`ErrUnknownModule`, `ErrAmbiguous`, …).

  This is `golden.sh` from the refactoring, made permanent and independent of the external samples.
- **Expected answers:**
  - The golden is reviewed by hand once.
  - For the Java project, the module facts are additionally checked by Spring Modulith, the methods by `javap` and the endpoints by Spring's mappings (as in P7), when the fixture is made.
- **Effort:** medium (writing the projects).

### P6: Sample tests must not pass silently

- **What:**
  - Add an environment variable `RI_SAMPLES=require`.
  - When it is set, a missing sample makes the test fail instead of skip.
  - Write the expected sample folders and commits into one place (`internal/repositoryintelligence/testdata/samples.json`), and check the pinned commit before the test runs, so a moved clone is noticed.
- **Why:** the regression and sample tests are the strongest checks. On this machine they must run, and a run must say when they did not.
- **Effort:** small.

### P7: Oracle comparisons as permanent tests

The javap / Spring / Go-toolchain comparisons that were run once in the scratch folder are turned into stored expectations:

| Fact | Oracle (run once, when the fixture is made) | Stored as |
|---|---|---|
| Java methods | `javap` on the compiled classes | `expected-methods.json` |
| Java call edges | bytecode `invoke*` instructions | `expected-calls.json` + `known-gaps.json` (J1–J4) |
| Spring endpoints | Spring's `RequestMappingHandlerMapping` | `expected-endpoints.json` |
| Spring Modulith modules and dependencies | `ApplicationModules.of(...)` | `expected-modules.json` |
| Go functions and calls | `go/types` + `golang.org/x/tools` callgraph (CHA) | `expected-calls.json` |
| Go internal-access | `go build` | expected error |

- **What the test checks:** exact sets.
  - A missing edge that is not in `known-gaps.json` fails.
  - A wrong edge (one the oracle does not have) always fails.
  - A fixed gap that is still listed fails too, so the list stays true.
- **Effort:** medium. The scripts exist in the scratch folder and need to be cleaned up and saved under `tools/oracles/`.

### P8: Metamorphic tests (no oracle needed)

Change the input in a controlled way and check that the answer changes exactly as expected:

| Change | Expected change |
|---|---|
| Add an unrelated class to one module | only that module's file list and exposed types change |
| Add an import of `inventory.api.Stock` in `order` | exactly one new dependency order → inventory |
| Move a type from `order` to `order.internal` while `payment` uses it | exactly one new `internal_access` violation |
| Rename the package `order` → `sales` | the same structure with the new name |
| Remove the only listener of an event | the trace from the publisher ends at the event |
| Remove a test method | exactly the methods it reached lose that test link |

They run on the in-repo project (P5), written in `t.TempDir()`. **Effort:** small per case.

### P9: Fuzz tests for the readers

- **What:** `FuzzParse` (Java parser), `FuzzMatches` (httppath), `FuzzValueInYAML` (properties).
- **Properties:** no panic, no endless loop (time limit), every method's start line ≤ end line, the line numbers lie inside the file.
- **Deterministic because:** a plain `go test` runs only the stored seed corpus (`testdata/fuzz/`). New inputs are found only when fuzzing on purpose (`go test -fuzz`), and every crash found is saved as a new seed.
- **Effort:** small.

### P10: Project matrix for analyzer selection

- **What:** a table-driven test of project shapes, checking the chosen analyzer, `Capabilities` and warnings:
  - Maven / Gradle,
  - modulith with modules / without modules,
  - explicitly-annotated strategy without an annotated package,
  - a custom strategy class,
  - a newer Spring Modulith version than checked,
  - Spring Boot without Spring Modulith,
  - Go with `internal/` / without / with `go.work`,
  - an empty folder.
- **Effort:** small. Much of it exists in single tests; one table makes the selection rules visible.

## 4. Suggested order

| Step | Tests | Why first |
|---|---|---|
| 1 | P6, P4 | small; makes the existing strong tests reliable and finds hidden order bugs |
| 2 | P1, P2 | closes the biggest validity gap (M1) |
| 3 | P3 | ties the RI to the experiment's tasks |
| 4 | P5 + P8 | permanent API golden without external samples |
| 5 | P7, P9, P10 | turns the one-off oracle results into regression tests; hardens the readers |

Each step ends like the refactoring steps: all tests green, the goldens reviewed, and a pause for review.

## 5. Done

### P6: sample tests must not pass silently (2026-10-09)

- **`internal/testsupport`** holds the list of samples with their pinned commits, written in Go (`types.go`) instead of the planned `samples.json`, so no file needs to be parsed.
- **`testsupport.SamplePath(t, name)`** is used by all 14 places that skipped before. It:
  - skips when the sample is missing;
  - fails instead with `RI_SAMPLES=require`;
  - always fails when the sample is at another commit or a tracked file is changed. Untracked files are allowed: notjusttours has a `.playwright-cli/` folder.
- **The regression tests now walk a fixed list of sample names**, not a map, so they run in the same order every time.
- Its own tests are in `testsupport_test.go`: missing sample, skip vs. require, wrong commit, changed file, untracked file.
- Run it on this machine with:

  ```
  RI_SAMPLES=require go test ./internal/repositoryintelligence/...
  ```

  No test skips there.

### P4: determinism (2026-10-09)

| Test | Where | What |
|---|---|---|
| `TestAnswersAreTheSameOnEveryRun` | RI root, `determinism_test.go` | analyzes each project twice with a new RI and compares every API answer byte for byte: modules, violations, methods, endpoints, cut answers (`Limit`, `MaxTokens`, `DetailNames`), the trace and tests of up to 40 endpoint handlers and 40 methods, the TaskContext and its text. It also checks that every `File` is relative with forward slashes. |
| `TestAnswersDoNotDependOnFileOrder` | `java/springmodulith/fileorder_test.go` | the Java analysis on the parsed files in their order and reversed; the answers are compared as sets (`testsupport.CanonicalJSON`) |
| `TestAnswersDoNotDependOnFileOrder` | `golang/gomodules/fileorder_test.go` | the same for Go: the packages, and the files of each package, reversed after loading |

- **Projects:**
  - Two small projects always run: `testsupport.JavaShop` (Spring Modulith with an event, a controller, a test, a cycle and an internal access) and `testsupport.GoShop`.
  - All ten samples run when they are on the machine.
- **Guard against empty answers:** a check makes sure the small projects give real answers (modules, a violation, endpoints, traces with steps, test links, TaskContext types), so comparing two runs is not comparing two empty results.

**What the tests found:** two answers depended on the order of the input files. Both are fixed, and neither fix changes any answer on the samples: the 33 golden answers are byte-identical, and the regression tests pass.
1. **Java test links** (`springboot/testlinks/new.go`):
   - In notjusttours one test request matches two endpoints that lead to the same method at the same level (`POST /gyg-sandbox/1/reserve` and `POST /1/reserve`).
   - The link named whichever endpoint came first in the file order.
   - The finder now works on a sorted copy of the endpoints.
2. **Go functions with the same ID** (`golang/flow/new.go`):
   - A package may have several `init` functions (go-monolith-example: `service.pb.go` and `service_int.pb.go`).
   - The first one *read* stood for all. Now the first one *by file and line* does, whatever the order.

**Not covered:**
- **Answer order:** the tests compare whether the same items are found. The order of the items is fixed by the sorted reading of the files and checked by the run-twice test.
- **Path separators:** paths with `\` versus `/` are only checked through the `File` fields of this machine (Windows). The test fails if a backslash appears.
