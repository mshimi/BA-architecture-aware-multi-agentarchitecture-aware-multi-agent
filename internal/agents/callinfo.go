package agents

import (
	"multi_agent/internal/tools"
)

// callInfo tells the tools who calls them and which guards of the run
// apply: a role that runs tests but changes nothing runs only the planned
// tests (G2); a role with a limit of test runs (Role.MaxTestRuns) runs
// only named test classes, that many times (G10). The counter is this
// attempt's: a task started again begins at zero.
func callInfo(task Task) tools.CallInfo {
	return tools.CallInfo{
		TaskID:            task.ID,
		Role:              task.Role.Name,
		ExpectedTests:     task.ExpectedOutput.Tests,
		ArchitectureTests: task.ArchitectureTests,
		Counter:           tools.NewCounter(),
		OnlyPlannedTests:  task.Role.runsTestsOnly(),
		MaxTestRuns:       task.Role.MaxTestRuns,
	}
}
