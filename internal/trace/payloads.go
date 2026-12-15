package trace

// The Data of the run's own events, as typed structs that cmd fills. The
// JSON names are the ones every trace.jsonl has had (snake_case keys for
// run_started, the record's field names for the evaluation and the end),
// so older traces decode into them too. The trace declares what it reads;
// it does not decode other layers' types by their field names.

// RunStarted is the Data of a run_started event: the run's settings and
// the snapshot it starts from.
type RunStarted struct {
	Task          string `json:"task"`
	Mode          string `json:"mode"`
	Provider      string `json:"provider"`
	Model         string `json:"model"`
	Project       string `json:"project"`
	ProjectCommit string `json:"project_commit"`
	HiddenTests   string `json:"hidden_tests"`
	Raw           bool   `json:"raw"` // the HTTP exchanges are saved too

	// The setup the telemetry records (telemetry.Setup).
	ToolCommit    string            `json:"tool_commit"`
	ToolDirty     bool              `json:"tool_dirty"`
	Limits        map[string]Limit  `json:"limits"`
	MaxRunTokens  int               `json:"max_run_tokens"`
	TokenCounting string            `json:"token_counting"`
	Effort        string            `json:"effort"`
	MaxAnswer     int               `json:"max_answer"`
	Harness       string            `json:"harness"`
	PromptHash    string            `json:"prompt_hash"`
	ConfigHash    string            `json:"config_hash"`
	TaskSetHash   string            `json:"task_set_hash"`
	BenchmarkTask string            `json:"benchmark_task,omitempty"` // e.g. "Z1A"; empty outside a benchmark
	PinnedCommit  string            `json:"pinned_commit"`
	Efforts       map[string]string `json:"efforts"`
	Series        string            `json:"series"`
	Gate          bool              `json:"gate"`

	// ViolationsBefore is the run's snapshot of the module rules, which is
	// also the gate's baseline: nil when not known (a project the Repository
	// Intelligence cannot analyze, or an older trace), empty for none.
	// ArchitectureTests are the project's architecture test classes.
	ViolationsBefore  []string `json:"violations_before"`
	ArchitectureTests []string `json:"architecture_tests"`
}

// Limit is the budget of one role in RunStarted.Limits.
type Limit struct {
	MaxSteps       int
	MaxTokens      int
	TimeoutSeconds float64
}

// Evaluation is the Data of an evaluation event: the check of the project
// after the task, in numbers; the whole evaluation is in telemetry.json
// next to the trace.
type Evaluation struct {
	BuildOK        bool
	CompilerErrors int

	FullSuite    bool
	TestsRun     int
	TestsPassed  int
	TestsFailed  int
	TestErrors   int
	TestsSkipped int

	HiddenTests       []string
	HiddenTestsRun    int
	HiddenTestsFailed int

	ArchitectureTestsRun    int
	ArchitectureTestsFailed int

	ArchitectureChecked bool
	ViolationsBefore    int
	ViolationsAfter     int
	NewViolations       []string

	ChangedFiles   []string
	PlannedFiles   int
	UnplannedEdits []string
	UnplannedNew   []string

	Problem string
	Seconds float64

	// For a benchmark task with properties (the Z family): the verdict per
	// property, the one verdict of the run (nil: adjudication) and why not.
	Properties map[string]string `json:",omitempty"`
	Solved     *bool             `json:",omitempty"`
	Labels     []string          `json:",omitempty"`
}

// RunEnded is the Data of a run_ended event: the run in numbers.
type RunEnded struct {
	Success      bool
	Status       string
	Problem      string `json:",omitempty"`
	Seconds      float64
	Steps        int
	RepairRounds int
	Tokens       Tokens
	Architecture GateComparison
}

// Tokens counts the tokens of a run's model calls.
type Tokens struct {
	Input  int
	Cached int
	Output int
	Total  int
}

// GateComparison is the gate's verdict against the architecture tests, as
// the telemetry compared them: for the audit trail's last line.
type GateComparison struct {
	GateCompared       bool
	GateFalsePositives int
	GateMisses         int
}
