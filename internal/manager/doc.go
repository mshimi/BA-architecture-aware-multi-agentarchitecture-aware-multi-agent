// Package manager contains the Team Manager (blueprint §21–25, §45).
//
// The Team Manager is the LLM-based planner. It reads the user task,
// explores the repository with its tools (read, and the Repository
// Intelligence unless in the baseline), and hands in a plan: what the task
// means, which modules, files and tests it concerns, and the tasks for the
// workers. It decides WHAT should happen, not when: the orchestrator runs
// the plan.
//
//   - models.go: UserTask, Mode (the two conditions of the experiment),
//     PlanResponse, Report;
//   - prompts.go: the manager's instructions and the planning and repair
//     messages;
//   - validation.go: the schema of the plan and its check (known roles,
//     dependencies, no cycle, the files and tests of the facts), done
//     before the plan is accepted;
//   - project.go: Project, the manager's view of the repository for that
//     check; cmd gives the adapter;
//   - service.go: Handle: plan, run, evaluate, and repair a bounded number
//     of times when the run did not succeed or a test failed.
//
// The manager plans with the agents' loop and a role of its own (RoleName);
// it never writes files or runs commands. It reads the workers' results
// through the agents' result functions, never by field name.
package manager
