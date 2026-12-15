package orchestration

import (
	"fmt"
	"slices"
	"strings"

	"multi_agent/internal/agents"
)

// ExecutionPlan is what the team manager decided should happen (blueprint
// §26): the tasks, which role does each, and which tasks must be done
// before another can start.
type ExecutionPlan struct {
	Summary string
	Tasks   []PlannedTask
}

// PlannedTask is one task of the plan.
type PlannedTask struct {
	ID        string   // e.g. "T1"
	Role      string   // a role name, e.g. "coder"
	Goal      string   // what to do
	Context   string   // facts the manager prepared for the task; optional
	DependsOn []string // the tasks that must succeed first

	// The typed part of the task: the files, callers and tests the manager
	// found, and what must pass when the task is done.
	Facts          agents.Facts
	ExpectedOutput agents.ExpectedOutput
}

// Validate checks the plan before anything runs: every task has an ID, a
// known role and a goal; dependencies name tasks of the plan; and there
// is no cycle. It lists every problem, so the manager can fix the plan at
// once.
func (p ExecutionPlan) Validate(roles map[string]bool) error {
	var problems []string
	if len(p.Tasks) == 0 {
		problems = append(problems, "the plan has no tasks")
	}
	ids := map[string]bool{}
	for i, task := range p.Tasks {
		switch {
		case task.ID == "":
			problems = append(problems, fmt.Sprintf("task %d has no ID", i+1))
		case ids[task.ID]:
			problems = append(problems, fmt.Sprintf("the ID %s is used twice", task.ID))
		}
		ids[task.ID] = true
		if !roles[task.Role] {
			problems = append(problems, fmt.Sprintf("%s: there is no role %q", task.ID, task.Role))
		}
		if strings.TrimSpace(task.Goal) == "" {
			problems = append(problems, fmt.Sprintf("%s has no goal", task.ID))
		}
	}
	for _, task := range p.Tasks {
		for _, dependency := range task.DependsOn {
			switch {
			case dependency == task.ID:
				problems = append(problems, fmt.Sprintf("%s depends on itself", task.ID))
			case !ids[dependency]:
				problems = append(problems, fmt.Sprintf("%s depends on %s, which is not in the plan", task.ID, dependency))
			}
		}
	}
	if len(problems) == 0 {
		if cycle := p.cycle(); cycle != nil {
			problems = append(problems, "the tasks depend on each other in a circle: "+strings.Join(cycle, " → "))
		}
	}
	if len(problems) > 0 {
		return fmt.Errorf("the plan is not valid: %s", strings.Join(problems, "; "))
	}
	return nil
}

// cycle returns the tasks of a dependency circle, e.g. T1 → T2 → T1, or nil.
func (p ExecutionPlan) cycle() []string {
	dependsOn := map[string][]string{}
	for _, task := range p.Tasks {
		dependsOn[task.ID] = task.DependsOn
	}
	const (
		unvisited = 0
		visiting  = 1
		done      = 2
	)
	state := map[string]int{}
	var path []string
	var visit func(id string) []string
	visit = func(id string) []string {
		switch state[id] {
		case visiting:
			start := 0
			for i, step := range path {
				if step == id {
					start = i
				}
			}
			return append(append([]string{}, path[start:]...), id)
		case done:
			return nil
		}
		state[id] = visiting
		path = append(path, id)
		for _, dependency := range dependsOn[id] {
			if cycle := visit(dependency); cycle != nil {
				return cycle
			}
		}
		path = path[:len(path)-1]
		state[id] = done
		return nil
	}
	for _, task := range p.Tasks {
		if cycle := visit(task.ID); cycle != nil {
			return cycle
		}
	}
	return nil
}

// CheckTeam checks guard G1 for the fixed team's roles (Policy.Team): the
// plan has exactly one task of the coder role and one of the tester role,
// and the tester depends on the coder. It holds for repair plans too: a
// repair is one fix and one check of it.
func (p ExecutionPlan) CheckTeam(coder, tester string) error {
	var coders, testers []PlannedTask
	for _, task := range p.Tasks {
		switch task.Role {
		case coder:
			coders = append(coders, task)
		case tester:
			testers = append(testers, task)
		}
	}
	var problems []string
	switch len(coders) {
	case 0:
		problems = append(problems, fmt.Sprintf("you planned no %s task", coder))
	case 1:
	default:
		problems = append(problems, fmt.Sprintf("you planned %d %s tasks", len(coders), coder))
	}
	switch len(testers) {
	case 0:
		problems = append(problems, fmt.Sprintf("you planned no %s task", tester))
	case 1:
	default:
		problems = append(problems, fmt.Sprintf("you planned %d %s tasks", len(testers), tester))
	}
	if len(coders) == 1 && len(testers) == 1 && !slices.Contains(testers[0].DependsOn, coders[0].ID) {
		problems = append(problems, fmt.Sprintf("the %s task %s does not depend on the %s task %s", tester, testers[0].ID, coder, coders[0].ID))
	}
	if len(problems) == 0 {
		return nil
	}
	return fmt.Errorf("plan one %s task and one %s task that depends on it; %s", coder, tester, strings.Join(problems, "; "))
}
