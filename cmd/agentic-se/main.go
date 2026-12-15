// agentic-se is the single binary of the multi-agent coding system: the
// team manager plans a user task, the orchestrator runs the plan with the
// workers, and the report is saved next to the runs.
//
//	agentic-se -project <copy of a project> -task "Move payment handling out of OrderService and use an event."
//	agentic-se -mode baseline -project <copy> -task "..."
//
// The workers change files and run builds: give a copy of the project.
//
// This package is the composition root: it is the only place that knows
// every layer and wires them together (the layers know only the ports
// they declare; see internal/architecture).
//
//   - main.go: the flags, the checks before a run, and the run itself;
//   - setup.go: what the run is made with (version, hashes, limits);
//   - wire.go: buildTeam, from the provider to the team manager;
//   - project.go: the project folder: the manager's view of it, the fresh
//     copy check, its commit;
//   - report.go: what is written after the run: the report, the telemetry,
//     the trace with its typed payloads.
package main

import (
	"context"
	"flag"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"time"

	"multi_agent/internal/evaluation"
	"multi_agent/internal/llm"
	"multi_agent/internal/llm/provider"
	"multi_agent/internal/manager"
	"multi_agent/internal/orchestration"
	"multi_agent/internal/telemetry"
	"multi_agent/internal/trace"
)

// config holds everything main needs to create the components.
type config struct {
	ProjectPath string
	RunsPath    string // where the runs and reports are saved
	Task        string
	Mode        manager.Mode
	Evaluate    bool   // check build, tests and architecture after the task
	HiddenTests string // a benchmark task's hidden tests, added for the evaluation only

	ArchitectureTests []string // the project's architecture test classes, counted on their own
	LLM               llm.Config

	TaskSet   string // the benchmark's task set, for its hash; default: from HiddenTests
	Series    string // the series the run belongs to; refused unless the program is committed and tagged
	FullSuite bool   // the evaluation runs the whole test suite (false: hidden and architecture tests only)
	Gate      bool   // the gate condition: ri_manager, the coder has ri_violations, the engine checks after every write

	// Efforts is the effort of every role (-effort, -effort-manager,
	// -effort-worker); the client is made with LLM.Effort.
	Efforts map[string]string

	// Trace saves every step of the run (internal/trace); TraceRaw also
	// saves every HTTP request to the provider and its answer.
	Trace    bool
	TraceRaw bool
}

func main() {
	cfg := loadConfig()
	if strings.TrimSpace(cfg.Task) == "" {
		fmt.Fprintln(os.Stderr, "agentic-se: give the task with -task")
		flag.Usage()
		os.Exit(2)
	}
	// The program's version and limits go into the record: runs of the
	// experiment must be made with the same, committed program. A run of a
	// series from the wrong worktree is refused first, without a key.
	if err := checkEfforts(cfg.Efforts); err != nil {
		fail(err)
	}
	// The limits of this run: the orchestrator's policy and the manager's
	// settings. They go into the config hash, so they are decided here once
	// and given to the team as they are.
	policy := orchestration.DefaultPolicy
	managerConfig := manager.DefaultConfig
	setup := runSetup(".", cfg, policy, managerConfig)
	setup.ArchitectureTests = cfg.ArchitectureTests
	setup.Series = cfg.Series
	if err := addTaskSet(&setup, taskSetFolder(cfg.TaskSet, cfg.HiddenTests)); err != nil {
		fail(fmt.Errorf("the task set cannot be read: %w", err))
	}
	setup.Task = benchmarkTask(cfg.TaskSet, cfg.HiddenTests)
	if cfg.Series != "" {
		if problem := checkSeries(setup, headTags(".")); problem != "" {
			fail(fmt.Errorf("-series %s: %s", cfg.Series, problem))
		}
	}
	ctx := context.Background()
	if cfg.LLM.APIKey == "" && cfg.LLM.BaseURL == "" {
		fail(fmt.Errorf("no API key: set the environment variable %s in this terminal first", provider.APIKeyVariable(cfg.LLM.Provider)))
	}
	if cfg.HiddenTests != "" {
		if err := checkFreshCopy(cfg.ProjectPath, cfg.HiddenTests); err != nil {
			fail(err)
		}
	}

	switch {
	case setup.ToolCommit == "":
		fmt.Fprintln(os.Stderr, "agentic-se: WARNING: the program's git commit is not known; run it from the repository's root")
	case setup.ToolDirty:
		fmt.Fprintln(os.Stderr, "agentic-se: WARNING: the program has uncommitted changes (commit "+setup.ToolCommit[:7]+
			"); this run is not one of a frozen experiment")
	}

	// The run's folder: the report, the telemetry and the trace of this run.
	started := time.Now()
	runID := started.Format("20060102-150405")
	folder := filepath.Join(cfg.RunsPath, "task-"+runID)
	var recorder *trace.Recorder
	if cfg.Trace {
		var err error
		if recorder, err = trace.New(folder); err != nil {
			fail(err)
		}
		if cfg.TraceRaw {
			ctx = llm.WithExchanges(ctx, recorder.Exchange)
		}
	}

	team, err := buildTeam(ctx, cfg, policy, managerConfig, recorder)
	if err != nil {
		fail(err)
	}
	// The run starts now: the trace records the settings and the snapshot.
	if recorder != nil {
		recorder.Record(runStartedEvent(cfg, setup, started, team.violationsBefore()))
	}
	meta := telemetry.Meta{Provider: cfg.LLM.Provider, Model: cfg.LLM.Model, Project: cfg.ProjectPath, Started: time.Now(), Setup: setup}
	if status, err := team.repo.Status(ctx); err == nil {
		meta.SnapshotID = status.SnapshotID
	}

	report := team.manager.Handle(ctx, manager.UserTask{ID: runID, Description: cfg.Task})
	meta.Seconds = time.Since(meta.Started).Seconds()
	showReport(report)

	// A run that failed because a model call failed (a wrong key, the
	// network, the provider), even after the retries, says nothing about
	// the agents: it is not a result of the experiment, so it is neither
	// evaluated nor recorded in the telemetry.
	if failure := modelFailure(report); report.Status == manager.StatusFailed && failure != "" {
		fmt.Println("== the run broke off because a model call failed: " + failure)
		fmt.Println("   it is not a result: no evaluation, no telemetry record. Prepare a new copy and run it again.")
		if recorder != nil {
			recorder.Record(trace.Event{Kind: trace.KindRunEnded, Reason: "a model call failed: " + failure})
			finishTrace(recorder)
		}
		os.Exit(1)
	}

	// What the team changed, before the evaluation copies the hidden tests in.
	if recorder != nil {
		saveDiff(ctx, recorder, cfg.ProjectPath)
	}

	var quality *evaluation.Quality
	// An escalated run changed no files: the manager asked twice and nothing ran.
	if cfg.Evaluate && report.Status != manager.StatusEscalated {
		fmt.Println("== evaluating: build, all tests, architecture, changed files")
		checked := team.evaluator.Evaluate(ctx, team.before, report.PlannedFiles())
		checked.Solved, checked.Labels = evaluation.Verdict(checked, report.Status == manager.StatusDone)
		quality = &checked
		showEvaluation(checked)
		if recorder != nil {
			recorder.Record(trace.Event{Kind: trace.KindEvaluation, Data: traceEvaluation(checked)})
		}
	}
	record := telemetry.Collect(report, meta, quality)
	fmt.Printf("== success: %v; %d tokens, %d search calls, %d read calls, %d RI queries, %d model calls\n",
		record.Success, record.Tokens.Total, record.Exploration.SearchCalls, record.Exploration.ReadCalls,
		record.Exploration.RIQueries, record.Steps)
	sink := telemetry.JSONLines{Path: filepath.Join(cfg.RunsPath, "telemetry.jsonl")}
	if err := sink.Record(record); err != nil {
		fmt.Fprintln(os.Stderr, "agentic-se: the telemetry could not be written:", err)
	}
	if path, err := saveReport(cfg.RunsPath, report, record); err != nil {
		fmt.Fprintln(os.Stderr, "agentic-se: the report could not be saved:", err)
	} else {
		fmt.Println("report:", path)
	}
	if recorder != nil {
		recorder.Record(trace.Event{Kind: trace.KindRunEnded, Data: traceRunEnded(record)})
		finishTrace(recorder)
	}
}

// loadConfig reads the settings from command line flags and the environment.
func loadConfig() config {
	projectPath := flag.String("project", ".", "path to the project; the workers change it, so give a copy")
	task := flag.String("task", "", "what the team should do")
	mode := flag.String("mode", string(manager.ModeRepositoryIntelligence), "repository_intelligence (everyone asks the Repository Intelligence), ri_manager (only the team manager does), or baseline (nobody)")
	providerName := flag.String("provider", "anthropic", "the LLM provider: anthropic or openai")
	model := flag.String("model", "claude-sonnet-5", "the model of the provider")
	hidden := flag.String("hidden", "", "a folder of hidden tests (a benchmark task's hidden/), copied into the project for the evaluation only")
	evaluate := flag.Bool("evaluate", true, "after the task, check build, all tests and architecture violations (no tokens)")
	architectureTests := flag.String("architecture-tests", "ModularityTests", "the project's architecture test classes, comma-separated; the evaluation counts them on their own")
	runsPath := flag.String("runs", "runs", "the folder the runs and reports are saved in (outside the project, so git does not see them)")
	baseURL := flag.String("base-url", "", "another address of the provider's API, e.g. an OpenAI-compatible server")
	effort := flag.String("effort", "", "how much a thinking model thinks: low, medium or high (e.g. claude-haiku-5-5); empty sends nothing (claude-haiku-4-5)")
	traceRun := flag.Bool("trace", true, "save every step of the run: trace.jsonl, trace.md and diff.patch in the run's folder")
	traceRaw := flag.Bool("trace-raw", false, "also save every HTTP request to the provider and its answer, byte for byte (large files)")
	taskSet := flag.String("task-set", "", "the benchmark's task set folder, for its hash in the record; default: two levels above -hidden")
	series := flag.String("series", "", "the series this run belongs to; the program must be committed and HEAD tagged with its version")
	effortManager := flag.String("effort-manager", "", "the manager's effort, when it differs from -effort (an optional condition: low, medium or high)")
	effortWorker := flag.String("effort-worker", "", "the coder's and the tester's effort, when it differs from -effort (an optional condition)")
	gate := flag.Bool("gate", false, "the gate condition (only with -mode ri_manager): the coder gets ri_violations, and the engine checks the module rules after every write")
	fullSuite := flag.Bool("full-suite", true, "the evaluation runs the whole test suite; false runs only the hidden and the architecture tests (regression suite)")
	flag.Parse()

	return config{
		ProjectPath:       *projectPath,
		RunsPath:          *runsPath,
		Task:              *task,
		Mode:              manager.Mode(*mode),
		Evaluate:          *evaluate,
		HiddenTests:       *hidden,
		ArchitectureTests: splitList(*architectureTests),
		Trace:             *traceRun || *traceRaw,
		TraceRaw:          *traceRaw,
		TaskSet:           *taskSet,
		Series:            *series,
		FullSuite:         *fullSuite,
		Gate:              *gate,
		Efforts:           roleEfforts(*effort, *effortManager, *effortWorker),
		LLM: llm.Config{
			Provider: *providerName,
			Model:    *model,
			APIKey:   os.Getenv(provider.APIKeyVariable(*providerName)),
			BaseURL:  *baseURL,
			Effort:   *effort,
		},
	}
}

func fail(err error) {
	fmt.Fprintln(os.Stderr, "agentic-se:", err)
	os.Exit(1)
}

// splitList splits a comma-separated flag into its parts, without empty
// ones.
func splitList(text string) []string {
	var parts []string
	for _, part := range strings.Split(text, ",") {
		if part = strings.TrimSpace(part); part != "" {
			parts = append(parts, part)
		}
	}
	return parts
}
