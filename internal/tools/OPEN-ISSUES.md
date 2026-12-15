# Agent tools: state and next steps

State: 2026-10-24.

## Folders (as in the blueprint, §3 and §32)

```text
internal/tools/
├── port.go, registry.go     Tool interface and Result; Catalog
├── schema.go, stats.go      argument schemas; counts for the experiment
├── workspace.go, command.go project folder guard; programs without a shell
├── filesystem/              list_files, read_file, apply_patch
├── search/                  search_code
├── git/                     git_status, git_diff
├── build/                   build_validate; build system, compiler errors
├── testing/                 run_tests; JUnit and go test results
├── shell/                   run_command; the allow-list
├── intelligence/            ri_* tools (the blueprint: "RI queries can also be exposed as tools")
├── toolset/                 ForProject(workspace, repo): all tools in one catalog
└── toolstest/               test helpers
```

The core (`tools`) imports none of the folders; each folder imports the core. `testing` and `shell` use `build` to find the build tool (and its wrapper script). `intelligence` and `toolset` import the Repository Intelligence: the ri_ tools ask it, and the tools that change files call its `FilesChanged`. No folder knows the team: the guards of a test run come with the call (`tools.CallInfo`), and the gate is the agents' (`internal/architecture` checks the imports).

## Done (steps 1 to 4)

| Tool | Capability | What it does |
|---|---|---|
| `list_files` | read | the files of a folder, sorted; recursive, glob pattern, limit |
| `read_file` | read | lines with line numbers, at most 400 per call, with a hint for the next call |
| `search_code` | read | literal or regex search, case, folder and file-pattern filters, sorted `file:line: text` |
| `ri_modules`, `ri_violations`, `ri_methods`, `ri_endpoints` | repository_intelligence | the Query API with scope, kinds, limit, detail and max_tokens (default 4,000) |
| `ri_trace`, `ri_tests` | repository_intelligence | trace and tests of a method or endpoint |
| `apply_patch` | write | exact text replacements (`old_text` → `new_text`), which must match exactly once; creates files; all edits or none; keeps the file's line endings; counts changed lines like git; marks the RI as out of date |
| `git_status` | read | branch and changed files, with paths from the project folder (also when the project is a folder inside a repository) |
| `git_diff` | read | unified diff or `stat_only`, unstaged or `staged`, for one path or the whole project, at most 64 KB |
| `build_validate` | execute | compiles main and test code without running tests (`mvn test-compile`, `gradle testClasses`, `go list -test -export`); lists the compiler errors as `file:line:column: message`, paths relative to the project |
| `run_tests` | execute | all tests or up to 50 named ones (`Class`, `Class#method`, `*` wildcard, Go test functions); timeout (default 600 s, at most 1,800 s); counts passed, failed, errors and skipped from the JUnit reports of this run or `go test -json`; each failure with its message and the top of the stack trace (12 lines); compiler errors when the code does not compile |
| `run_command` | execute | one program of the allow-list with its arguments, no shell: `go` (build, vet, test, list, mod, fmt, doc, env, version), `gofmt`, `git` (log, show, diff, status, blame, grep, ls-files, rev-parse, shortlog, describe), `mvn` goals (compile … package, dependency:tree, help:effective-pom), `gradle` tasks; `mvnw`/`gradlew` when the project has them; exit code, stdout and stderr, 16 KB each; timeout default 120 s |

How the build and test tools stay safe and exact:
- **Allow-listed:** the build tool comes from the project's build file: `pom.xml` → `mvnw`/`mvn`, `build.gradle(.kts)` → `gradlew`/`gradle`, `go.work` or `go.mod` → `go`. The arguments are fixed in code. The model only names tests, and a test name must match `^[A-Za-z_*][A-Za-z0-9_$.*]*(#…)?$`, so it can't be read as an option.
- **No shell**, a timeout, and the last 1 MB of the output kept (a build's summary is at its end).
- **Go:** `run_tests` uses `-vet=off`, and `build_validate` uses `go list -test -export` instead of `go vet`. go vet fails on findings in code that compiles (go-rest-api: 19 "unkeyed fields"), `go test -c` can't name two packages with the same base name (wtf), and `go test -run ^$` would still start every `TestMain`. In a `go.work` workspace the package pattern is `work`, because `./...` finds only the root module (wild-workouts).
- **Clean messages:** old JUnit reports from earlier runs are not read; Maven's Windows paths (`/C:/…`) become project paths; javac's `symbol:`/`location:` lines are added to "cannot find symbol"; terminal color codes are removed.
- **`run_command` refuses** programs that are not in the list, subcommands, goals and tasks that are not allowed (`go run`, `go generate`, `git push`, `mvn exec:exec`), flags that start other programs or change settings outside the project (`go test -exec`, `-toolexec`, `-vettool`, `go env -w`, `git --ext-diff`, `--output`, Gradle `--init-script`), git flags before the subcommand (`git -c …`), and every argument or flag value that is absolute or contains `..`. After each call the RI is marked out of date (`gofmt -w`, `go mod tidy` change files).
- **The allow-list is not a sandbox:** tests and build scripts are project code the model can change, and they run on the host. The Docker sandbox (T3c) is the real boundary.
- **Timeouts stop the whole process tree** (`taskkill /T` on Windows, a process group on Unix). Before, a timeout stopped `go test` or `mvn.cmd` but left the test binary or java running.

How the tools work together:
- **Catalog:** definitions per capability (a role sees only its tools). The catalog checks argument names and required arguments against the schema, refuses tools outside the role, and counts every call.
- **Stats** for the experiment: calls per tool and per capability, errors per tool, characters returned, file reads, unique files, duplicate reads, lines read, files written, lines added and removed.
- **Guards** of a test run come with the call (`tools.CallInfo`): the agent loop says whether the caller may run only the plan's tests (G2) or how many runs it has (G10); the tools do not know the team's roles.
- **Workspace:** every path stays inside the project. `..`, absolute paths and symlinks that lead out are refused, and so are `.git`, `target`, `build`, `node_modules`, `.idea`, `vendor`, `out`, `dist` and `.gradle`.
- **Errors** come back as results the model can act on: what was wrong, and which tool or argument to use instead.
- **`cmd/toolcall`:** calls a tool by hand (`-list` prints what the model sees).

Checked end to end on a git copy of spring-modulith-with-ddd:
- `apply_patch` added a call to `CirculationDesk.placeHold`, and the next `ri_trace` showed it without a restart
- `git_status` and `git_diff` showed the change, and the line counts of `apply_patch` (+5 -0) equal git's
- `run_command` `mvn -B dependency:tree -Dincludes=org.springframework.modulith` shows the five Modulith artifacts (2.0.5); `git log --oneline -3` works
- `run_tests` with a 4 s timeout: stopped, and no java process is left
- `build_validate`: "build ok (maven)" in 8 s. With a broken call, both tools name `CirculationDesk.java:40:13: cannot find symbol; symbol: method getIdd(); location: variable hold of type example.borrow.domain.Hold`
- `run_tests` with `CirculationDeskTest` and `BorrowJMoleculesTests#*`: 7 passed (7 s); all tests: 13 passed (15 s). A broken assertion: `FAILED example.borrow.CirculationDeskTest#patronCanPlaceHold` with expected/actual and the line. An unknown test name: "no tests ran"

Checked on the six Go samples (D:\programmierung\go-samples):

| Sample | build_validate | run_tests |
|---|---|---|
| go-backend-architecture | ok | 459 passed |
| go-rest-api | ok | 68 passed, 4 failed (no PostgreSQL on 127.0.0.1:5432) |
| golang-gin-realworld-example-app | ok | 10 passed, 6 failed (go-sqlite3 needs cgo) |
| wild-workouts-go-ddd-example (`go.work`) | ok | 64 passed, 8 failed (no Firestore project) |
| wtf | 13 compiler errors: `undefined: html.*Template` (templ code not generated) | many failed (go-sqlite3 needs cgo) |
| go-monolith-example | compiler errors in `ms/auth/internal/dal/methods_integration_test.go` (it needs the helpers of a file with a build tag) | — |

The failures are real: missing services, cgo, and generated code; the reports name them.

Checked on notjusttours:
- the same call gives the same output twice
- `max_tokens` is kept, and a cut answer says so
- path escapes and build folders are refused
- duplicate reads are counted
- `git_status` and `git_diff` read the real repository; the project is the folder `demo` inside it

## Next steps

| # | Tool / work | Notes |
|---|---|---|
| T1 | `delete_file`, renaming files | `apply_patch` changes and creates files, but can't delete or move them yet |
| T2 | RI `Synchronize` | **done** (2026-10-24): the RI owns its freshness. A tool that changes files calls `FilesChanged`, and `Synchronize` analyzes the project again only when files changed since the last analysis; questions wait meanwhile. Open: it analyzes the whole project (about 1 s on notjusttours); an update of only the changed files would be faster |
| T3a | `run_tests` on Gradle | written and unit-tested (arguments, JUnit reports in `build/test-results/test`), but not yet run on a real Gradle project |
| T3b | Maven multi-module projects | the reports are read from `target/` of the project root only; the reports of submodules (`*/target/surefire-reports`) are not read yet |
| T3c | Docker sandbox | `run_tests` runs on the host; a container behind the same tool would isolate the project's tests (decided: later) |
| T4a | `run_command`: more programs | the allow-list (`shell.DefaultRules`) has go, gofmt, read-only git, Maven goals and Gradle tasks; others (npm, docker, curl) only when a task needs them |
| T4b | Separate capability for `run_command` | it shares `execute` with `run_tests`; a capability of its own would let a role run tests without free commands |
| T5 | ~~Mapping to the LLM providers~~ | **done**, see `internal/llm/doc.go`. Open: a check against the real APIs (`cmd/llmcall` with `ANTHROPIC_API_KEY` or `OPENAI_API_KEY`; so far only a fake server that speaks both APIs); OpenAI's newer Responses API; `strict` tool schemas for OpenAI (they need every property in `required`) |
| T6 | ~~Agent loop~~ | **done**, see `internal/agents/doc.go`: roles (Coder, Tester), the finish tool with a checked result (`tools.Validate`), budget of steps, tokens and time, `Outcome` with status, result, steps, tokens and tool calls. Checked with a scripted model and, end to end, with a fake Anthropic server on a copy of spring-modulith-with-ddd (apply_patch → build_validate → an invalid result refused → a valid one accepted). Open: Reviewer and the other roles; the role prompts tried with real models; tool counts per task (the catalog's Stats are per run, see T8) |
| T9 | ~~Orchestrator~~ | **done**, see `internal/orchestration/doc.go`: plan check (IDs, roles, dependencies, cycles), scheduling by dependencies (write/execute roles alone, read-only ones in parallel), earlier results in the context of the next task, budgets per role and per run, retry only when the model could not be reached, cancellation, the run saved after every change (`internal/persistence/runstore`: `run.json` and one conversation file per task); `cmd/runplan` runs a plan from a JSON file. Checked end to end with a fake Anthropic server on a copy of spring-modulith-with-ddd: coder (apply_patch, build_validate) → tester (run_tests: 5 passed), the tester got the coder's changed files. Open: see T10 |
| T10 | ~~Team manager~~ | **done**, see `internal/manager/doc.go`: the manager explores with its tools and hands in a `PlanResponse` (interpretation, impact, tasks, assumptions, questions); the plan is checked inside the loop (`Role.Check`: roles, dependencies, cycles), so a broken plan goes back to the manager; then plan → orchestrator → evaluation → at most `MaxRepairs` (1) repair plans from the results; `Report` with plans, runs and the tokens of manager and workers together. **Experiment modes:** `-mode baseline` removes the Repository Intelligence from the manager and every worker (`RolesFor`; a baseline with RI roles is refused), the prompts are the same in both modes. `cmd/agentic-se -task ...` runs the whole team and saves `report.json`. Checked end to end with a fake Anthropic server in both modes (cycle refused, plan run, coder and tester succeeded; baseline: 0 RI tools for everyone). Open: a run with a real model; a Reviewer role; the manager's prompt tried and tuned on the refactoring tasks of the experiment |
| T7 | ~~Prepared context (Experiment mode)~~ | **done**, see `internal/repositoryintelligence/taskcontext`: a deterministic TaskContext from the Query API (research plan §44–51): types named in the task (also as `Type.method`, camelCase methods, `POST /path`, test classes, file names) and by keyword, with module, file, signatures and lines; their modules, the modules around them and what those expose; violations there; the tests that reach the named code, nearest first. Ranking and a budget (2,000 tokens, 6 modules, 8 types, 10 tests) leave out the lowest-ranked items first and say so. In `-mode repository_intelligence` the manager gets it for planning and every worker when its task starts (built then, so it shows the earlier tasks' changes, through the same Repository Intelligence as the tools); the baseline gets none (refused otherwise). Kept for the experiment: `TaskRun.Prepared` and `Report.Prepared` with text, tokens, items left out, snapshot. `toolcall -context "<task>"` prints one. Checked: spring-modulith-with-ddd (about 1,000 tokens; the tester's context after the coder's change shows the shifted lines), notjusttours (`POST /api/cart` + discount → `addToCart`, `PromoCodeDiscountResolver` in `promocode`, 3 tests, 1,676 tokens; project unchanged). Open: the budget and ranking tried on the experiment's tasks; the optional condition C (structural index without Modulith architecture) |
| T8 | ~~Telemetry~~ | **done**, see `internal/telemetry/port.go`: one `TaskRecord` per user task (the experiment's unit) with tokens (input, cached, output, total, also per agent and per model call), exploration (search, read, list calls, RI queries, file reads, unique files, duplicate reads over all agents, lines read, files and lines changed), steps, repair rounds, prepared context size, and an `AgentRecord` per planning and worker task; each agent now counts its own tool calls (`Outcome.Tools`, `Outcome.CallUsage`). After the task the evaluation (`internal/evaluation`, its own layer since 2026-10-24) checks, without tokens and the same in both conditions: build, all tests, new architecture violations (before vs after; projects without architecture rules count as not checked), changed files and those no plan named (a heuristic for unrelated changes). Success = done + build ok + no failed test + no new violation. `agentic-se` appends the record to `runs/telemetry.jsonl` (JSON Lines instead of the blueprint's SQLite: no driver outside the standard library) and saves `telemetry.json` with the report; `cmd/metrics` turns the file into the comparison table per condition (tokens, search and read calls, runtime per successful task, and more). Checked end to end with the fake server in both modes on a copy of spring-modulith-with-ddd (13 tests, architecture checked, 1 changed file, planned). Open: hidden tests (research concept §16) belong to the benchmark harness that copies them in; agents' earlier attempts are only in the task's token total |

## Known limits

- The symlink test is skipped on Windows without the right to create symlinks; the check in `Resolve` is still there.
- `search_code` reads the files on every call (no index). On notjusttours (about 2,900 source files) that is fast enough; an index could come later.
- The RI tools need an initialized Repository Intelligence. When it can't analyze the project, they answer with a setup error, and the read tools still work.
