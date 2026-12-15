package taskcontext

import (
	"context"

	ri "multi_agent/internal/repositoryintelligence"
)

// Build builds the context of a task (research plan §47):
//
//	task text → candidate types → their modules → the modules around them
//	and what those expose → violations there → tests of the named code →
//	files and lines → budget
//
// Candidates come from the words of the task: type names ("OrderService",
// also in "OrderService.java"), "Type.method", method names in camelCase
// ("placeHold"), endpoints ("POST /api/orders"), module names, and
// keywords that are part of type names ("payment" → PaymentService).
// The ranking (§50) puts named types first, then types found by a named
// method or endpoint, then those found by a keyword.
func Build(ctx context.Context, repo ri.RepositoryIntelligence, request Request, budget Budget) (TaskContext, error) {
	result := TaskContext{Mode: ri.ModeArchitecture, Role: request.Role}
	if status, err := repo.Status(ctx); err == nil {
		result.SnapshotID = status.SnapshotID
	}
	methods, err := repo.Methods(ctx, ri.Filter{Detail: ri.DetailFull})
	if err != nil {
		return result, err
	}
	modules, err := repo.Modules(ctx, ri.Filter{Detail: ri.DetailFull})
	if err != nil {
		return result, err
	}

	index := newIndex(methods.Items)
	found := index.candidates(ctx, repo, request.Task)
	result.Types, result.Dropped = index.types(ctx, repo, found, budget.MaxTypes)

	var dropped int
	result.Modules, dropped = moduleContext(modules.Items, result.Types, request.Task, budget.MaxModules)
	result.Dropped += dropped
	result.Violations = violations(ctx, repo, result.Modules)
	result.Tests, dropped = tests(ctx, repo, found, result.Types, budget.MaxTests)
	result.Dropped += dropped

	result.Dropped += result.fit(budget.MaxTokens)
	result.Tokens = estimateTokens(result.Render())
	return result, nil
}
