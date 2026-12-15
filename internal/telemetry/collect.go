package telemetry

import (
	"sort"
	"time"

	"multi_agent/internal/agents"
	"multi_agent/internal/evaluation"
	"multi_agent/internal/llm"
	"multi_agent/internal/manager"
	"multi_agent/internal/tools"
)

// The tools whose calls the exploration measures count (Exploration.
// SearchCalls, ReadCalls, ListCalls), by the names the toolset registers
// them under. The telemetry only reads data and does not import the tool
// adapters, so the names are written here once; a test in cmd/agentic-se
// checks that the catalog has them.
const (
	SearchTool = "search_code"
	ReadTool   = "read_file"
	ListTool   = "list_files"
)

// Meta is what the report does not know about a task.
type Meta struct {
	Provider   string
	Model      string
	Project    string
	SnapshotID string
	Started    time.Time
	Seconds    float64
	Setup      Setup
}

// Collect builds the record of a user task from the manager's report and
// the evaluation (nil when the task was not evaluated).
//
// The task's tokens are the report's: every model call of every attempt.
// The agents' records hold the last attempt of each task; a task is only
// started again when the model could not be reached, so earlier attempts
// made few calls.
func Collect(report manager.Report, meta Meta, quality *evaluation.Quality) TaskRecord {
	record := TaskRecord{
		TaskID:      report.Task.ID,
		Description: report.Task.Description,
		Mode:        string(report.Mode),
		Condition:   condition(report, meta.Setup.Efforts),
		Provider:    meta.Provider,
		Model:       meta.Model,
		Project:     meta.Project,
		SnapshotID:  meta.SnapshotID,
		Started:     meta.Started,
		Seconds:     meta.Seconds,
		Setup:       meta.Setup,
		Status:      string(report.Status),
		Problem:     report.Problem,
		Tokens:      tokens(report.Usage),
		Quality:     quality,
	}
	if len(report.Runs) > 1 {
		record.RepairRounds = len(report.Runs) - 1
	}
	for _, round := range report.Questions {
		record.Questions += len(round.Questions)
	}
	record.QuestionRounds = len(report.Questions)
	record.OpenQuestions = len(report.OpenQuestions)
	record.Arbitrated = report.Arbitrated
	record.Escalated = report.Status == manager.StatusEscalated
	record.Success = report.Status == manager.StatusDone && (quality == nil || quality.Passed())
	changed := changedSet(report, quality)

	var snapshots []tools.Snapshot
	for i, planning := range report.Planning {
		agent := agentRecord(planning, changed)
		record.PlanRefusals += planning.FinishRefusals
		agent.Run, agent.Role, agent.State = i, manager.RoleName, string(planning.Status)
		if i < len(report.Prepared) {
			agent.ContextTokens = report.Prepared[i].Tokens
			record.Context.add(report.Prepared[i])
		}
		record.Agents = append(record.Agents, agent)
		record.Steps += planning.Steps
		snapshots = append(snapshots, planning.Tools)
	}
	// The planning after the arbiter's answer: the manager's, of the first
	// plan, with its own row so that the planning rows stay one per plan.
	if report.Arbitration != nil {
		agent := agentRecord(*report.Arbitration, changed)
		agent.Run, agent.ID, agent.Role, agent.State = 0, report.Arbitration.TaskID, manager.RoleName, string(report.Arbitration.Status)
		agent.Arbitrated = true
		record.Agents = append(record.Agents, agent)
		record.Steps += report.Arbitration.Steps
		record.PlanRefusals += report.Arbitration.FinishRefusals
		snapshots = append(snapshots, report.Arbitration.Tools)
	}
	for i, run := range report.Runs {
		for _, task := range run.Tasks {
			if task.Prepared != nil {
				record.Context.add(*task.Prepared)
			}
			if task.Outcome == nil {
				continue // skipped or cancelled before it ran
			}
			agent := agentRecord(*task.Outcome, changed)
			agent.Run, agent.ID, agent.Role, agent.State, agent.Attempts = i, task.ID, task.Role, string(task.State), task.Attempts
			if task.Prepared != nil {
				agent.ContextTokens = task.Prepared.Tokens
			}
			record.Agents = append(record.Agents, agent)
			record.Steps += task.Outcome.Steps
			snapshots = append(snapshots, task.Outcome.Tools)
		}
	}
	record.Architecture = architectureRecord(report, quality)
	record.Exploration = sum(snapshots)
	record.Exploration.ExplorationReads = explorationReads(snapshots, changed)
	return record
}

// changedSet is the set of files the team changed: the evaluation's list,
// or without an evaluation the files the agents wrote.
func changedSet(report manager.Report, quality *evaluation.Quality) map[string]bool {
	changed := map[string]bool{}
	if quality != nil {
		for _, file := range quality.ChangedFiles {
			changed[file] = true
		}
		return changed
	}
	for _, run := range report.Runs {
		for _, task := range run.Tasks {
			if task.Outcome == nil {
				continue
			}
			for _, file := range task.Outcome.Tools.FilesWritten {
				changed[file] = true
			}
		}
	}
	return changed
}

// explorationReads counts the distinct files read, by any of the given
// agents, that are not among the changed files.
func explorationReads(snapshots []tools.Snapshot, changed map[string]bool) int {
	read := map[string]bool{}
	for _, snapshot := range snapshots {
		for _, file := range snapshot.Files {
			if !changed[file] {
				read[file] = true
			}
		}
	}
	return len(read)
}

func agentRecord(outcome agents.Outcome, changed map[string]bool) AgentRecord {
	agent := AgentRecord{
		ID:             outcome.TaskID,
		Steps:          outcome.Steps,
		Seconds:        outcome.Duration.Seconds(),
		Tokens:         tokens(outcome.Usage),
		Exploration:    exploration(outcome.Tools),
		FinishRefusals: outcome.FinishRefusals,
		Effort:         outcome.Effort,
	}
	agent.Exploration.ExplorationReads = explorationReads([]tools.Snapshot{outcome.Tools}, changed)
	for _, usage := range outcome.CallUsage {
		agent.Calls = append(agent.Calls, tokens(usage))
	}
	return agent
}

func (c *ContextSize) add(prepared agents.PreparedContext) {
	c.Prepared++
	c.Tokens += prepared.Tokens
	c.Dropped += prepared.Dropped
}

func tokens(usage llm.Usage) Tokens {
	return Tokens{Input: usage.InputTokens, Cached: usage.CachedTokens, Output: usage.OutputTokens, Total: usage.InputTokens + usage.OutputTokens}
}

// exploration reads one agent's tool counts.
func exploration(snapshot tools.Snapshot) Exploration {
	result := Exploration{
		ToolCalls:      snapshot.TotalCalls,
		SearchCalls:    snapshot.Calls[SearchTool],
		ReadCalls:      snapshot.Calls[ReadTool],
		ListCalls:      snapshot.Calls[ListTool],
		RIQueries:      snapshot.ByCapability[tools.CapabilityRepositoryIntelligence] + snapshot.ByCapability[tools.CapabilityArchitecture],
		FileReads:      snapshot.FileReads,
		UniqueFiles:    snapshot.UniqueFiles,
		DuplicateReads: snapshot.DuplicateReads,
		LinesRead:      snapshot.LinesRead,
		Characters:     snapshot.Characters,
		FilesWritten:   len(snapshot.FilesWritten),
		LinesAdded:     snapshot.LinesAdded,
		LinesRemoved:   snapshot.LinesRemoved,
		Truncated:      snapshot.Truncated,
		Withheld:       snapshot.Withheld,
	}
	for _, errors := range snapshot.Errors {
		result.ToolErrors += errors
	}
	return result
}

// sum adds up the agents' tool counts. Unique files and duplicate reads
// are counted over all agents: a file the tester reads again after the
// coder read it is a duplicate read of the task.
func sum(snapshots []tools.Snapshot) Exploration {
	var total Exploration
	read := map[string]bool{}
	written := map[string]bool{}
	for _, snapshot := range snapshots {
		one := exploration(snapshot)
		total.ToolCalls += one.ToolCalls
		total.ToolErrors += one.ToolErrors
		total.SearchCalls += one.SearchCalls
		total.ReadCalls += one.ReadCalls
		total.ListCalls += one.ListCalls
		total.RIQueries += one.RIQueries
		total.FileReads += one.FileReads
		total.LinesRead += one.LinesRead
		total.Characters += one.Characters
		total.LinesAdded += one.LinesAdded
		total.LinesRemoved += one.LinesRemoved
		total.Truncated += one.Truncated
		total.Withheld += one.Withheld
		for _, path := range snapshot.Files {
			read[path] = true
		}
		for _, path := range snapshot.FilesWritten {
			written[path] = true
		}
	}
	total.UniqueFiles = len(read)
	total.DuplicateReads = total.FileReads - len(read)
	total.FilesWritten = len(written)
	return total
}

// condition names the experiment's condition of a run: the mode, with
// "+gate" for the gate condition, and "+effort(m/w)" when the manager's
// effort differs from the workers' (the optional condition of milestone 8),
// in that order: ri_manager+gate+effort(high/low). Such runs are never
// pooled with the main series.
func condition(report manager.Report, efforts map[string]string) string {
	name := string(report.Mode)
	if report.Gate {
		name += "+gate"
	}
	if efforts[manager.RoleName] != efforts[agents.Coder.Name] {
		name += "+effort(" + efforts[manager.RoleName] + "/" + efforts[agents.Coder.Name] + ")"
	}
	return name
}

// architectureRecord sums up the checks of the module rules the team saw
// (the audit trail, book ch. 9): every check of every agent, their time,
// the violations the coders introduced and removed and how many steps they
// survived, and the gate's last check against the project's architecture
// test. The test is the ground truth; the RI's own ViolationsAfter would
// compare the RI with itself. With violations at the run's start the
// failing test says nothing about the gate, so no miss is counted then.
func architectureRecord(report manager.Report, quality *evaluation.Quality) ArchitectureRecord {
	var record ArchitectureRecord
	if quality != nil {
		record.FinalViolations = quality.ViolationsAfter
	}

	// Every agent's checks: the plannings, the arbitration, the workers.
	var outcomes []agents.Outcome
	outcomes = append(outcomes, report.Planning...)
	if report.Arbitration != nil {
		outcomes = append(outcomes, *report.Arbitration)
	}
	var coders []agents.Outcome // in the order they ran
	for _, run := range report.Runs {
		for _, task := range run.Tasks {
			if task.Outcome == nil {
				continue
			}
			outcomes = append(outcomes, *task.Outcome)
			if task.Role == agents.Coder.Name {
				coders = append(coders, *task.Outcome)
			}
		}
	}
	for _, outcome := range outcomes {
		for _, check := range outcome.ArchitectureChecks {
			record.ChecksSeen++
			switch check.Kind {
			case agents.CheckTests:
				record.ChecksByTests++
				record.ArchitectureTestRuns++
				if !check.Mixed {
					record.CheckSeconds += check.Duration.Seconds()
				}
			default:
				record.ChecksByGate++
				record.CheckSeconds += check.Duration.Seconds()
			}
		}
	}

	// The coders' gate and query checks: what was introduced, removed, and
	// for how many steps (within a task: steps restart per task).
	introduced := map[string]bool{}
	// lastGood is the coders' last check that worked; lastFailed says that
	// the very last check failed. A failed check has no violations: it would
	// make every violation look removed, and the gate look right.
	var lastGood *agents.ArchitectureCheck
	lastFailed := false
	for _, coder := range coders {
		firstSeen := map[string]int{}
		for i := range coder.ArchitectureChecks {
			check := &coder.ArchitectureChecks[i]
			if check.Kind == agents.CheckTests {
				continue
			}
			lastFailed = check.Error != ""
			if lastFailed {
				continue
			}
			lastGood = check
			now := map[string]bool{}
			for _, violation := range check.Introduced {
				now[violation] = true
				introduced[violation] = true
				if _, known := firstSeen[violation]; !known {
					firstSeen[violation] = check.Step
				}
			}
			for violation, step := range firstSeen {
				if !now[violation] {
					record.StepsSurvived = append(record.StepsSurvived, check.Step-step)
					delete(firstSeen, violation)
				}
			}
		}
	}
	record.ViolationsIntroduced = len(introduced)
	if lastGood != nil {
		stillThere := map[string]bool{}
		for _, violation := range lastGood.Introduced {
			stillThere[violation] = true
		}
		for violation := range introduced {
			if !stillThere[violation] {
				record.ViolationsRemoved++
			}
		}
	}
	sort.Ints(record.StepsSurvived)

	// The gate is compared only when its last word was a working check.
	if lastGood == nil || lastFailed || quality == nil || quality.ArchitectureTestsRun == 0 {
		return record
	}
	record.GateCompared = true
	switch {
	case quality.ArchitectureTestsFailed == 0:
		record.GateFalsePositives = len(lastGood.Introduced)
	case len(lastGood.Introduced) == 0 && lastGood.Existing == 0:
		record.GateMisses = 1
	}
	return record
}
