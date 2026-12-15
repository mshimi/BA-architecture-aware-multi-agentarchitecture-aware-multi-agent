package manager

import (
	"multi_agent/internal/agents"
	"multi_agent/internal/llm"
	"multi_agent/internal/orchestration"
)

// UserTask is what the user asks the team to do.
type UserTask struct {
	ID          string
	Description string
}

// Mode is the condition of the experiment a task runs in.
type Mode string

const (
	// ModeBaseline: the manager and the workers explore the repository with
	// search, read, git and test tools only (condition A).
	ModeBaseline Mode = "baseline"

	// ModeRepositoryIntelligence: they also ask the Repository Intelligence
	// (condition B).
	ModeRepositoryIntelligence Mode = "repository_intelligence"

	// ModeManagerIntelligence: only the team manager asks the Repository
	// Intelligence and gets its prepared context; the workers work as in the
	// baseline and get the facts from the manager's plan. This saves the
	// Repository Intelligence's tools and context in every worker call.
	ModeManagerIntelligence Mode = "ri_manager"
)

// workersUseIntelligence is true when the workers ask the Repository
// Intelligence in a mode.
func workersUseIntelligence(mode Mode) bool {
	return mode == ModeRepositoryIntelligence
}

// PlanResponse is the manager's plan (blueprint §25). It is checked
// before the orchestrator gets it (see validation.go).
type PlanResponse struct {
	Interpretation string `json:"interpretation"` // what the user wants, in the manager's words

	// Impact is embedded, so its fields are at the top level of the JSON:
	// "modules", "files" and "tests" next to "tasks".
	Impact

	Tasks               []PlannedTask `json:"tasks"`
	Assumptions         []string      `json:"assumptions"`
	UnresolvedQuestions []string      `json:"unresolved_questions"` // with no tasks: what the user must answer first
}

// Impact is the part of the repository the task concerns, as far as the
// manager found it.
type Impact struct {
	Modules []string `json:"modules"`
	Files   []string `json:"files"`
	Tests   []string `json:"tests"`
}

// PlannedTask is one task of the plan, as the model writes it. Facts and
// ExpectedOutput are the typed part (milestone 1 of v2.0.0); Context is for
// the reasons and constraints.
type PlannedTask struct {
	ID             string                `json:"id"`
	Role           string                `json:"role"`
	Goal           string                `json:"goal"`
	Context        string                `json:"context"`
	DependsOn      []string              `json:"depends_on"`
	Facts          agents.Facts          `json:"facts"`
	ExpectedOutput agents.ExpectedOutput `json:"expected_output"`
}

// executionPlan turns the plan into the orchestrator's form.
func (p PlanResponse) executionPlan() orchestration.ExecutionPlan {
	plan := orchestration.ExecutionPlan{Summary: p.Interpretation}
	for _, task := range p.Tasks {
		plan.Tasks = append(plan.Tasks, orchestration.PlannedTask{
			ID: task.ID, Role: task.Role, Goal: task.Goal, Context: task.Context, DependsOn: task.DependsOn,
			Facts: task.Facts, ExpectedOutput: task.ExpectedOutput,
		})
	}
	return plan
}

// Report is everything the team did for a user task: the plans, the runs
// of the orchestrator, and the tokens of the manager and the workers
// together, for the experiment's counts per task.
type Report struct {
	Task   UserTask
	Mode   Mode
	Gate   bool // the gate condition: ri_manager with the architecture check after every write
	Status ReportStatus

	Plans    []PlanResponse           // the first plan, then the repair plans
	Planning []agents.Outcome         // the manager's planning, one per plan
	Prepared []agents.PreparedContext // the contexts prepared for the planning; none in the baseline
	Runs     []orchestration.Run      // one per plan that ran

	// Questions are the manager's questions, per round: round 1 from the
	// first planning, round 2 when it asked again after the arbiter.
	Questions []QuestionRound

	// Arbitrated says that the manager asked and got the arbiter's answer;
	// Arbitration is that second planning (not in Planning, which holds one
	// planning per plan).
	Arbitrated  bool
	Arbitration *agents.Outcome

	// OpenQuestions came with a plan that has tasks: the plan ran, and the
	// questions are kept as what the manager left open.
	OpenQuestions []string

	Problem string    // for StatusFailed and StatusEscalated: what went wrong
	Usage   llm.Usage // manager and workers

	// OwnTestFailures are failing tests the team wrote itself; they do not
	// count as production failures and started no repair (Config.OwnFiles).
	OwnTestFailures []string
}

// PlannedFiles returns the paths of every file the plans name, the first
// plan and the repairs: the files the tasks change and the targets of
// moves, in the plans' form. The evaluation compares them with the files
// the team changed.
func (r Report) PlannedFiles() []string {
	var files []string
	for _, plan := range r.Plans {
		for _, task := range plan.Tasks {
			for _, file := range task.Facts.Files {
				files = append(files, file.Path)
				if file.To != "" {
					files = append(files, file.To)
				}
			}
		}
	}
	return files
}

// ReportStatus says how a user task ended.
type ReportStatus string

const (
	StatusDone      ReportStatus = "done"      // the last run succeeded and no test failed
	StatusFailed    ReportStatus = "failed"    // the work did not succeed, also not after the repairs
	StatusEscalated ReportStatus = "escalated" // the manager asked again after the arbiter's answer

	// StatusQuestions is in v1 records only: a run that ended with the
	// manager's questions. Since v2.0.0 the arbiter answers them, and a
	// second round ends as escalated.
	StatusQuestions ReportStatus = "questions"
)

// QuestionRound is one round of the manager's questions.
type QuestionRound struct {
	Round     int // 1: the first planning, 2: after the arbiter's answer
	Questions []string
}
