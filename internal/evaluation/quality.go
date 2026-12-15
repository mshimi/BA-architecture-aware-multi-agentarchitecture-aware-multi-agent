package evaluation

import "encoding/json"

// Quality is the check of the project after a task (research plan §70):
// does it build, do the tests pass, did the change break architecture
// rules, and which files changed. The telemetry records it as it is; its
// field names are the ones in every telemetry.jsonl since v1.
type Quality struct {
	BuildOK        bool
	CompilerErrors int

	FullSuite    bool // the whole suite ran; false: only the architecture and the hidden tests (regression suite)
	TestsRun     int  // all tests that ran, the hidden ones included
	TestsPassed  int
	TestsFailed  int
	TestErrors   int
	TestsSkipped int

	HiddenTests       []string // the benchmark task's hidden test classes; none outside a benchmark
	HiddenTestsRun    int
	HiddenTestsFailed int

	// The project's own architecture tests (Evaluator.ArchitectureTests,
	// e.g. Spring Modulith's ModularityTests), counted on their own. They are
	// part of TestsRun too, so a failure here also fails the task.
	ArchitectureTestsRun    int
	ArchitectureTestsFailed int

	// The architecture rules the Repository Intelligence finds broken. They
	// are recorded, not judged: success depends on the project's own tests
	// (ArchitectureTests), not on the tool under study.
	ArchitectureChecked bool // false when the project has no architecture rules (e.g. plain Go)
	ViolationsBefore    int
	ViolationsAfter     int
	NewViolations       []string // broken rules that were not broken before
	ViolationsAfterList []string // all broken rules after the task (since v2.1.0; opaque lines)

	ChangedFiles []string // relative to the project, build output left out

	// Compared, as exact paths, with the files of every plan's tasks
	// (facts.files, path and to). UnplannedEdits is the plan-recall
	// measure: existing files the team changed, deleted or moved that no
	// plan named, e.g. a missed caller. UnplannedNew is reported, not
	// judged: a new helper class is a design decision no plan anticipates.
	PlannedFiles   int
	UnplannedEdits []string
	UnplannedNew   []string

	// UnplannedFiles is filled by v1 records only (a heuristic over the
	// plans' prose); not filled since v2.0.0.
	UnplannedFiles []string `json:",omitempty"`

	Problem string  // what could not be checked
	Seconds float64 // the evaluation's wall time

	// The fields below are filled for a benchmark task with properties (the
	// Z family, Evaluator.Task); nil otherwise.

	// Properties is the verdict per property: "pass", "lost" (the team's
	// change broke it), "unknown" (not decidable without a look by hand) or
	// "n/a" (the task does not check it).
	Properties map[string]string `json:",omitempty"`

	// Solved is the one verdict of the run: true, false, or nil when the
	// evaluation cannot decide and a person must (adjudication). Labels say
	// why a run is not solved; several may apply.
	Solved *bool    `json:",omitempty"`
	Labels []string `json:",omitempty"`

	// Methods are the test methods that did not pass, with the evidence an
	// adjudicator needs. SuiteLost and SuiteUnknown count the project's own
	// tests among them.
	Methods      []MethodVerdict `json:",omitempty"`
	SuiteLost    int             `json:",omitempty"`
	SuiteUnknown int             `json:",omitempty"`

	// Reports are the observations the hidden tests write without judging
	// them (R1 the dependency direction, R2 the isolation diagnostic).
	Reports map[string]json.RawMessage `json:",omitempty"`

	// Undecidable says why the evaluation did not run through (the tests
	// did not run, the hidden tests did not compile); "" when it did.
	Undecidable string `json:",omitempty"`

	// SuiteSkipped says why the project's own suite did not run: the hidden
	// tests lost a property, which makes the run not solved whatever the
	// suite says. "" when the suite ran. TestsRun and the architecture test
	// counts are zero then.
	SuiteSkipped string `json:",omitempty"`

	// Rerun is the second run of the methods whose first failure was an
	// await timeout (the timeout route); nil when none timed out.
	Rerun *Rerun `json:",omitempty"`

	// ConfigurationTouched are the changed files under src/main/resources
	// and the build files: evidence when an error looks like infrastructure.
	ConfigurationTouched []string `json:",omitempty"`
}

// Passed says whether the project is in a good state after the task: it
// builds, no test fails (the architecture tests included), the hidden tests
// (if any) ran and passed, and everything could be checked. The violations
// the Repository Intelligence finds do not count: the tool under study must
// not judge the runs it takes part in.
func (q Quality) Passed() bool {
	hidden := len(q.HiddenTests) == 0 || (q.HiddenTestsRun > 0 && q.HiddenTestsFailed == 0)
	return q.BuildOK && q.TestsFailed == 0 && q.TestErrors == 0 && hidden && q.Problem == ""
}
