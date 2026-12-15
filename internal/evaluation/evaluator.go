package evaluation

import (
	"time"

	"multi_agent/internal/benchmark"
	ri "multi_agent/internal/repositoryintelligence"
	"multi_agent/internal/tools"
)

// Evaluator checks the project after a task: build, tests, architecture
// rules, changed files.
type Evaluator struct {
	Workspace   *tools.Workspace
	Repo        ri.RepositoryIntelligence // the same as the tools', so it sees their changes
	TestTimeout time.Duration

	// HiddenTests is a folder of tests the team never saw, at the project's
	// paths (src/test/java/...): a benchmark task's checks. They are copied
	// into the project for the evaluation. Optional.
	HiddenTests string

	// ArchitectureTests are the project's own test classes that check the
	// architecture, e.g. "ModularityTests" (Spring Modulith's verify). Their
	// result is counted on its own, from the full test run. Optional.
	ArchitectureTests []string

	// SkipFullSuite runs only the architecture tests and the hidden tests,
	// not the whole suite: for the regression suite, where those decide.
	// Quality.FullSuite says which evaluation a record had.
	SkipFullSuite bool

	// Task is the benchmark task the hidden tests belong to, when known:
	// its properties, flaky list and diagnostic drive the verdict
	// (Quality.Properties, Solved). nil outside a benchmark.
	Task *benchmark.Task
}
