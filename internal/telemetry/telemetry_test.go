package telemetry

import (
	"encoding/json"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"

	"multi_agent/internal/agents"
	"multi_agent/internal/evaluation"
	"multi_agent/internal/llm"
	"multi_agent/internal/manager"
	"multi_agent/internal/orchestration"
	"multi_agent/internal/tools"
)

func outcome(id string, steps, input, output int, snapshot tools.Snapshot) *agents.Outcome {
	usage := llm.Usage{InputTokens: input, CachedTokens: input / 2, OutputTokens: output}
	var calls []llm.Usage
	for i := 0; i < steps; i++ {
		calls = append(calls, llm.Usage{InputTokens: input / steps, OutputTokens: output / steps})
	}
	return &agents.Outcome{TaskID: id, Status: agents.StatusFinished, Steps: steps, Usage: usage, CallUsage: calls,
		Duration: 2 * time.Second, Tools: snapshot}
}

// report: the manager planned (with the RI), the coder and the tester ran,
// a test failed, and one repair round fixed it.
func sampleReport() manager.Report {
	plan := outcome("plan", 3, 3000, 300, tools.Snapshot{Calls: map[string]int{"ri_modules": 1, "ri_tests": 1, "read_file": 1},
		ByCapability: map[tools.Capability]int{tools.CapabilityRepositoryIntelligence: 2, tools.CapabilityRead: 1}, TotalCalls: 3, FileReads: 1, UniqueFiles: 1, LinesRead: 40, Files: []string{"Order.java"}, Characters: 900})
	coder := outcome("T1", 4, 8000, 800, tools.Snapshot{Calls: map[string]int{"search_code": 2, "read_file": 2, "apply_patch": 1},
		Errors: map[string]int{"search_code": 1}, TotalCalls: 5, FileReads: 2, UniqueFiles: 2, LinesRead: 120,
		Files: []string{"Order.java", "OrderTest.java"}, FilesWritten: []string{"Order.java"}, LinesAdded: 5, LinesRemoved: 1})
	tester := outcome("T2", 2, 4000, 200, tools.Snapshot{Calls: map[string]int{"read_file": 1, "run_tests": 1},
		TotalCalls: 2, FileReads: 1, UniqueFiles: 1, LinesRead: 30, Files: []string{"OrderTest.java"}})
	repairCoder := outcome("R1", 2, 3000, 100, tools.Snapshot{Calls: map[string]int{"apply_patch": 1}, TotalCalls: 1,
		FilesWritten: []string{"Order.java"}, LinesAdded: 1, LinesRemoved: 1})
	return manager.Report{
		Task:     manager.UserTask{ID: "U1", Description: "Fix the order."},
		Mode:     manager.ModeRepositoryIntelligence,
		Status:   manager.StatusDone,
		Plans:    []manager.PlanResponse{{Impact: manager.Impact{Files: []string{"src/Order.java"}, Tests: []string{"OrderTest"}}}, {}},
		Planning: []agents.Outcome{*plan, *outcome("repair-1", 1, 2000, 100, tools.Snapshot{})},
		Prepared: []agents.PreparedContext{{Tokens: 800, Dropped: 2}, {Tokens: 700}},
		Runs: []orchestration.Run{
			{Tasks: []orchestration.TaskRun{
				{ID: "T1", Role: "coder", State: orchestration.TaskSucceeded, Attempts: 1, Outcome: coder, Prepared: &agents.PreparedContext{Tokens: 900}},
				{ID: "T2", Role: "tester", State: orchestration.TaskSucceeded, Attempts: 1, Outcome: tester, Prepared: &agents.PreparedContext{Tokens: 600, Dropped: 1}},
			}},
			{Tasks: []orchestration.TaskRun{
				{ID: "R1", Role: "coder", State: orchestration.TaskSucceeded, Attempts: 2, Outcome: repairCoder},
				{ID: "R2", Role: "tester", State: orchestration.TaskSkipped}, // never ran
			}},
		},
		Usage: llm.Usage{InputTokens: 21000, CachedTokens: 9000, OutputTokens: 1600},
	}
}

func TestCollect(t *testing.T) {
	quality := evaluation.Quality{BuildOK: true, TestsRun: 13, TestsPassed: 13}
	record := Collect(sampleReport(), Meta{Provider: "anthropic", Model: "claude-sonnet-5", Seconds: 95.5}, &quality)

	if !record.Success || record.Status != "done" || record.Mode != "repository_intelligence" || record.RepairRounds != 1 || record.Seconds != 95.5 {
		t.Errorf("record: %+v", record)
	}
	// The task's tokens are the report's: every call of every attempt.
	if record.Tokens != (Tokens{Input: 21000, Cached: 9000, Output: 1600, Total: 22600}) {
		t.Errorf("tokens: %+v", record.Tokens)
	}
	if record.Steps != 3+1+4+2+2 {
		t.Errorf("steps: %d", record.Steps)
	}
	want := Exploration{ToolCalls: 11, ToolErrors: 1, SearchCalls: 2, ReadCalls: 4, RIQueries: 2,
		FileReads: 4, UniqueFiles: 2, DuplicateReads: 2, LinesRead: 190, Characters: 900,
		FilesWritten: 1, LinesAdded: 6, LinesRemoved: 2, ExplorationReads: 2}
	if record.Exploration != want {
		t.Errorf("exploration:\n got %+v\nwant %+v", record.Exploration, want)
	}
	if record.Context != (ContextSize{Prepared: 4, Tokens: 3000, Dropped: 3}) {
		t.Errorf("context: %+v", record.Context)
	}

	// One record per agent that ran: two plannings and three workers.
	if len(record.Agents) != 5 {
		t.Fatalf("agents: %+v", record.Agents)
	}
	planning, coder, repair := record.Agents[0], record.Agents[2], record.Agents[4]
	if planning.Role != "manager" || planning.ID != "plan" || planning.State != "finished" || planning.ContextTokens != 800 ||
		planning.Exploration.RIQueries != 2 || len(planning.Calls) != 3 {
		t.Errorf("planning: %+v", planning)
	}
	if coder.ID != "T1" || coder.Role != "coder" || coder.State != "succeeded" || coder.ContextTokens != 900 ||
		coder.Tokens.Total != 8800 || coder.Seconds != 2 || coder.Exploration.SearchCalls != 2 {
		t.Errorf("coder: %+v", coder)
	}
	if repair.Run != 1 || repair.ID != "R1" || repair.Attempts != 2 {
		t.Errorf("repair: %+v", repair)
	}
}

func TestCollectKeepsTheSetup(t *testing.T) {
	setup := Setup{ToolCommit: "3bc6ab4", Limits: map[string]Limit{"coder": {MaxSteps: 40, MaxTokens: 150_000}}, MaxRunTokens: 500_000}
	record := Collect(sampleReport(), Meta{Model: "m", Setup: setup}, nil)
	if record.Setup.ToolCommit != "3bc6ab4" || record.Setup.Limits["coder"].MaxTokens != 150_000 || record.Setup.MaxRunTokens != 500_000 {
		t.Errorf("setup: %+v", record.Setup)
	}
}

func TestSuccessNeedsAGoodEvaluation(t *testing.T) {
	report := sampleReport()
	for _, quality := range []evaluation.Quality{
		{BuildOK: false},
		{BuildOK: true, TestsFailed: 1},
		{BuildOK: true, TestErrors: 1},
		{BuildOK: true, Problem: "tests: mvn did not finish"},
		{BuildOK: true, HiddenTests: []string{"BenchmarkA1Tests"}, HiddenTestsRun: 2, HiddenTestsFailed: 1},
		{BuildOK: true, HiddenTests: []string{"BenchmarkA1Tests"}}, // they did not run
	} {
		if Collect(report, Meta{}, &quality).Success {
			t.Errorf("success with %+v", quality)
		}
	}
	// The Repository Intelligence's violations are recorded, not judged: the
	// project's own architecture tests decide (they are part of the tests).
	judged := evaluation.Quality{BuildOK: true, NewViolations: []string{"cycle: order → payment"}}
	if !Collect(report, Meta{}, &judged).Success {
		t.Error("violations the RI finds must not decide success")
	}
	failedArchitecture := evaluation.Quality{BuildOK: true, TestsRun: 5, TestsFailed: 1, ArchitectureTestsRun: 1, ArchitectureTestsFailed: 1}
	if Collect(report, Meta{}, &failedArchitecture).Success {
		t.Error("a failed architecture test is a failed test")
	}
	report.Status = manager.StatusFailed
	if Collect(report, Meta{}, &evaluation.Quality{BuildOK: true}).Success {
		t.Error("a failed task is no success")
	}
	report.Status = manager.StatusDone
	if !Collect(report, Meta{}, nil).Success {
		t.Error("without an evaluation, the team's word counts")
	}
}

func TestExplorationReads(t *testing.T) {
	report := sampleReport()
	quality := evaluation.Quality{BuildOK: true, ChangedFiles: []string{"Order.java"}}
	record := Collect(report, Meta{}, &quality)
	// Read: Order.java (changed) and OrderTest.java (not changed).
	if record.Exploration.ExplorationReads != 1 {
		t.Errorf("task: %d exploration reads", record.Exploration.ExplorationReads)
	}
	if coder := record.Agents[2]; coder.Exploration.ExplorationReads != 1 {
		t.Errorf("coder: %+v", coder.Exploration)
	}
}

func TestPlanRefusals(t *testing.T) {
	report := sampleReport()
	report.Planning[0].FinishRefusals = 2
	report.Planning[1].FinishRefusals = 1
	record := Collect(report, Meta{}, nil)
	if record.PlanRefusals != 3 || record.Agents[0].FinishRefusals != 2 {
		t.Errorf("refusals: %d, planning %d", record.PlanRefusals, record.Agents[0].FinishRefusals)
	}
}

func TestJSONLines(t *testing.T) {
	path := filepath.Join(t.TempDir(), "runs", "telemetry.jsonl")
	sink := JSONLines{Path: path}
	first := Collect(sampleReport(), Meta{Model: "m"}, &evaluation.Quality{BuildOK: true})
	second := first
	second.TaskID, second.Mode, second.Success = "U2", "baseline", false
	for _, record := range []TaskRecord{first, second} {
		if err := sink.Record(record); err != nil {
			t.Fatal(err)
		}
	}
	records, err := ReadJSONLines(path)
	if err != nil || len(records) != 2 || records[1].TaskID != "U2" || records[0].Exploration != first.Exploration || !records[0].Quality.BuildOK {
		t.Fatalf("got %+v %v", records, err)
	}
	content, _ := os.ReadFile(path)
	if strings.Count(string(content), "\n") != 2 {
		t.Error("one line per record")
	}
}

func TestSummaryAndMarkdown(t *testing.T) {
	record := func(id, mode string, success bool, tokens, search, read int, seconds float64) TaskRecord {
		return TaskRecord{TaskID: id, Mode: mode, Status: "done", Success: success, Seconds: seconds,
			Tokens:      Tokens{Input: tokens - 1000, Output: 1000, Total: tokens},
			Exploration: Exploration{SearchCalls: search, ReadCalls: read}, Quality: &evaluation.Quality{BuildOK: true}}
	}
	records := []TaskRecord{
		record("U1", "repository_intelligence", true, 30000, 1, 4, 100),
		record("U2", "baseline", true, 50000, 10, 12, 200),
		record("U3", "baseline", false, 40000, 8, 9, 150),
		record("U4", "repository_intelligence", true, 34000, 3, 6, 120),
	}
	summaries := Summarize(records)
	if len(summaries) != 2 || summaries[0].Mode != "baseline" || summaries[0].Tasks != 2 || summaries[0].Successful != 1 || summaries[1].Tokens != 64000 {
		t.Fatalf("summaries: %+v", summaries)
	}
	text := Markdown(summaries, records)
	for _, want := range []string{
		"| Measure | baseline | repository_intelligence |",
		"| Successful | 1 (50%) | 2 (100%) |",
		// The baseline's failed task counts: 90,000 tokens for one success.
		"| **Tokens per successful task** | 90000 | 32000 |",
		"| Search calls per successful task | 18.0 | 2.0 |",
		"| Runtime per successful task (s) | 350 | 110 |",
		"| U3 | baseline | done | false | 40000 | 8 | 9 | 0 | ok | 0 | – | – | 0 | – | 150 |",
	} {
		if !strings.Contains(text, want) {
			t.Errorf("the table misses %q:\n%s", want, text)
		}
	}
	none := Markdown(Summarize([]TaskRecord{record("U5", "baseline", false, 1000, 1, 1, 1)}), nil)
	if !strings.Contains(none, "| **Tokens per successful task** | – |") {
		t.Errorf("no successes:\n%s", none)
	}
}

func TestArbitrationIsRecorded(t *testing.T) {
	report := sampleReport()
	report.Questions = []manager.QuestionRound{{Round: 1, Questions: []string{"Which?", "Keep it?"}}}
	report.Arbitrated = true
	report.Arbitration = outcome("plan-arbiter", 2, 1500, 150, tools.Snapshot{})
	report.Arbitration.FinishRefusals = 1
	report.OpenQuestions = []string{"Public?"}
	record := Collect(report, Meta{}, nil)
	if record.Questions != 2 || record.QuestionRounds != 1 || record.OpenQuestions != 1 || !record.Arbitrated || record.Escalated {
		t.Errorf("record: %+v", record)
	}
	arbiter := record.Agents[2]
	if arbiter.ID != "plan-arbiter" || arbiter.Role != "manager" || !arbiter.Arbitrated || arbiter.Run != 0 || record.PlanRefusals != 1 {
		t.Errorf("arbiter row: %+v, refusals %d", arbiter, record.PlanRefusals)
	}
	report.Status = manager.StatusEscalated
	if escalated := Collect(report, Meta{}, nil); !escalated.Escalated || escalated.Success {
		t.Error("an escalated run is recorded as such and is not successful")
	}
}

func TestCheckSeries(t *testing.T) {
	hash := strings.Repeat("a", 64)
	one := TaskRecord{TaskID: "r1", Model: "m", Setup: Setup{Harness: "v2.0.0", PromptHash: hash, ConfigHash: hash, TaskSetHash: hash, Effort: "medium"}}
	two := one
	two.TaskID = "r2"
	if err := CheckSeries([]TaskRecord{one, two}); err != nil {
		t.Errorf("equal records: %v", err)
	}
	two.Setup.TaskSetHash = strings.Repeat("b", 64)
	err := CheckSeries([]TaskRecord{one, two})
	if err == nil || err.Error() != "records 1 (r1) and 2 (r2) differ in TaskSetHash: aaaaaaaaaaaa… vs bbbbbbbbbbbb…" {
		t.Errorf("got %v", err)
	}
	two = one
	two.Model = "other"
	if err := CheckSeries([]TaskRecord{one, two}); err == nil || !strings.Contains(err.Error(), "differ in Model") {
		t.Errorf("a different model: %v", err)
	}
	if err := CheckSeries([]TaskRecord{{TaskID: "old1"}, {TaskID: "old2"}}); err != nil {
		t.Errorf("v1 records without hashes are one series: %v", err)
	}
}

func TestGateFalsePositive(t *testing.T) {
	report := sampleReport()
	coder := report.Runs[1].Tasks[0].Outcome // the repair coder ran last
	coder.ArchitectureChecks = []agents.ArchitectureCheck{{Step: 2, Trigger: "apply_patch", Introduced: []string{"cycle: a → b"}}}
	report.Runs[0].Tasks[0].Outcome.ArchitectureChecks = []agents.ArchitectureCheck{{Step: 5, Trigger: "apply_patch"}}

	passed := evaluation.Quality{BuildOK: true, ArchitectureTestsRun: 3}
	record := Collect(report, Meta{}, &passed).Architecture
	if !record.GateCompared || record.GateFalsePositives != 1 || record.GateMisses != 0 || record.ChecksByGate != 2 {
		t.Errorf("the gate saw a violation the test does not confirm: %+v", record)
	}

	coder.ArchitectureChecks[0].Introduced = nil
	failed := evaluation.Quality{BuildOK: true, ArchitectureTestsRun: 3, ArchitectureTestsFailed: 1}
	if record := Collect(report, Meta{}, &failed).Architecture; record.GateMisses != 1 || record.GateFalsePositives != 0 {
		t.Errorf("the test failed and the gate showed nothing: %+v", record)
	}

	notRun := evaluation.Quality{BuildOK: false}
	if record := Collect(report, Meta{}, &notRun).Architecture; record.GateCompared || record.GateMisses != 0 || record.GateFalsePositives != 0 {
		t.Errorf("the test did not run: %+v", record)
	}
	report.Gate, report.Mode = true, manager.ModeManagerIntelligence
	if condition := Collect(report, Meta{}, nil).Condition; condition != "ri_manager+gate" {
		t.Errorf("condition: %s", condition)
	}
}

// withChecks is a report whose coders (first run and repair) and tester
// saw the given checks.
func withChecks(coder, tester, repair []agents.ArchitectureCheck) manager.Report {
	report := sampleReport()
	report.Runs[0].Tasks[0].Outcome.ArchitectureChecks = coder
	report.Runs[0].Tasks[1].Outcome.ArchitectureChecks = tester
	report.Runs[1].Tasks[0].Outcome.ArchitectureChecks = repair
	return report
}

func TestArchitectureRecord(t *testing.T) {
	coder := []agents.ArchitectureCheck{
		{Kind: agents.CheckGate, Step: 6, Duration: 900 * time.Millisecond, Introduced: []string{"cycle"}},
		{Kind: agents.CheckGate, Step: 8, Duration: 900 * time.Millisecond},
	}
	tester := []agents.ArchitectureCheck{{Kind: agents.CheckTests, Step: 3, Duration: 14200 * time.Millisecond, Tests: 3}}
	quality := evaluation.Quality{BuildOK: true, ViolationsAfter: 0, ArchitectureTestsRun: 3}
	record := Collect(withChecks(coder, tester, nil), Meta{}, &quality).Architecture
	if record.ViolationsIntroduced != 1 || record.ViolationsRemoved != 1 || len(record.StepsSurvived) != 1 || record.StepsSurvived[0] != 2 ||
		record.ChecksByTests != 1 || record.ChecksByGate != 2 || record.ChecksSeen != 3 || record.CheckSeconds < 16 || record.ArchitectureTestRuns != 1 {
		t.Errorf("record: %+v", record)
	}
	// A mixed run is a check, but its 15 minutes are not the check's.
	tester = append(tester, agents.ArchitectureCheck{Kind: agents.CheckTests, Step: 5, Duration: 900 * time.Second, Tests: 3, Mixed: true})
	mixed := Collect(withChecks(coder, tester, nil), Meta{}, &quality).Architecture
	if mixed.ChecksByTests != 2 || mixed.CheckSeconds != record.CheckSeconds || mixed.ArchitectureTestRuns != 2 {
		t.Errorf("mixed: %+v", mixed)
	}
}

func TestViolationSeenByTwoCodersCountsOnce(t *testing.T) {
	coder := []agents.ArchitectureCheck{{Kind: agents.CheckGate, Step: 4, Introduced: []string{"x"}}}
	repair := []agents.ArchitectureCheck{
		{Kind: agents.CheckQuery, Step: 1, Introduced: []string{"x"}},
		{Kind: agents.CheckGate, Step: 3},
	}
	record := Collect(withChecks(coder, nil, repair), Meta{}, nil).Architecture
	if record.ViolationsIntroduced != 1 || record.ViolationsRemoved != 1 || len(record.StepsSurvived) != 1 || record.StepsSurvived[0] != 2 {
		t.Errorf("record: %+v", record)
	}
}

func TestOldRecordsHaveEmptyArchitecture(t *testing.T) {
	old := `{"TaskID":"20261010-091200","Mode":"baseline","Status":"done","Success":true,"Tokens":{"Total":1000},"Quality":{"BuildOK":true,"UnplannedFiles":["a"]}}`
	var record TaskRecord
	if err := json.Unmarshal([]byte(old), &record); err != nil {
		t.Fatal(err)
	}
	if record.Architecture.ChecksSeen != 0 || record.Architecture.GateCompared || record.Quality.UnplannedFiles[0] != "a" {
		t.Errorf("old record: %+v", record.Architecture)
	}
	table := ArchitectureTable([]TaskRecord{record})
	if !strings.Contains(table, "| baseline | 1 | – | – | – | – | – | – | – | – | – |") {
		t.Errorf("table:\n%s", table)
	}
}

func TestConditionLabel(t *testing.T) {
	report := sampleReport()
	report.Mode, report.Gate = manager.ModeManagerIntelligence, true
	same := map[string]string{"manager": "medium", "coder": "medium", "tester": "medium"}
	routed := map[string]string{"manager": "high", "coder": "low", "tester": "low"}
	if got := Collect(report, Meta{Setup: Setup{Efforts: same}}, nil).Condition; got != "ri_manager+gate" {
		t.Errorf("one effort: %s", got)
	}
	if got := Collect(report, Meta{Setup: Setup{Efforts: routed}}, nil).Condition; got != "ri_manager+gate+effort(high/low)" {
		t.Errorf("routed efforts: %s", got)
	}
	report.Planning[0].Effort = "high"
	if agent := Collect(report, Meta{}, nil).Agents[0]; agent.Effort != "high" {
		t.Errorf("the agent's effort: %q", agent.Effort)
	}
}

func TestCheckSeriesComparesArchitectureTests(t *testing.T) {
	one := TaskRecord{TaskID: "r1", Setup: Setup{ArchitectureTests: []string{"ModularityTests"}}}
	two := TaskRecord{TaskID: "r2", Setup: Setup{ArchitectureTests: []string{"ModularityTests", "ArchitectureTests"}}}
	if err := CheckSeries([]TaskRecord{one, two}); err == nil || !strings.Contains(err.Error(), "differ in ArchitectureTests") {
		t.Errorf("got %v", err)
	}
}

func TestCheckSeriesComparesEffortsWithinACondition(t *testing.T) {
	medium := map[string]string{"manager": "medium", "coder": "medium", "tester": "medium"}
	low := map[string]string{"manager": "low", "coder": "low", "tester": "low"}
	routed := map[string]string{"manager": "high", "coder": "low", "tester": "low"}
	record := func(id, condition, effort string, efforts map[string]string, gate bool) TaskRecord {
		return TaskRecord{TaskID: id, Mode: "ri_manager", Condition: condition, Model: "m",
			Setup: Setup{Harness: "v2.1.0", Effort: effort, Efforts: efforts, Gate: gate}}
	}
	// The main series, its gate condition and an optional effort condition: one series.
	series := []TaskRecord{
		record("r1", "ri_manager", "medium", medium, false),
		record("r2", "ri_manager+gate", "medium", medium, true),
		record("r3", "ri_manager+effort(high/low)", "medium", routed, false),
		record("r4", "ri_manager", "medium", medium, false),
	}
	if err := CheckSeries(series); err != nil {
		t.Errorf("conditions with their own gate and efforts are one series: %v", err)
	}
	// Two ri_manager records with different efforts are not.
	mixed := []TaskRecord{record("r1", "ri_manager", "medium", medium, false), record("r2", "ri_manager", "low", low, false)}
	err := CheckSeries(mixed)
	if err == nil || err.Error() != "records 1 (r1) and 2 (r2) of condition ri_manager differ in Effort: medium vs low" {
		t.Errorf("got %v", err)
	}
}

// TestErroredLastCheck: a failed check has no violations; it must not make
// the introduced ones look removed, nor the gate look right.
func TestErroredLastCheck(t *testing.T) {
	coder := []agents.ArchitectureCheck{
		{Kind: agents.CheckGate, Step: 4, Introduced: []string{"x"}},
		{Kind: agents.CheckGate, Step: 6, Error: "cannot parse Foo.java"},
	}
	quality := evaluation.Quality{BuildOK: true, ArchitectureTestsRun: 3}
	record := Collect(withChecks(coder, nil, nil), Meta{}, &quality).Architecture
	if record.ViolationsIntroduced != 1 || record.ViolationsRemoved != 0 || record.GateCompared || record.GateFalsePositives != 0 {
		t.Errorf("record: %+v", record)
	}
	// A failed check in between does not matter when the last one worked.
	coder = append(coder, agents.ArchitectureCheck{Kind: agents.CheckGate, Step: 8})
	record = Collect(withChecks(coder, nil, nil), Meta{}, &quality).Architecture
	if record.ViolationsRemoved != 1 || !record.GateCompared || record.GateFalsePositives != 0 {
		t.Errorf("record: %+v", record)
	}
}
