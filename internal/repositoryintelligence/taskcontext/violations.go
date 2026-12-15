package taskcontext

import (
	"context"

	ri "multi_agent/internal/repositoryintelligence"
)

// violations returns the broken rules of the task's own modules.
func violations(ctx context.Context, repo ri.RepositoryIntelligence, modules []Module) []ri.Violation {
	all, err := repo.Violations(ctx, ri.Filter{Detail: ri.DetailFull})
	if err != nil {
		return nil
	}
	own := map[string]bool{}
	for _, module := range modules {
		if !module.neighbor {
			own[module.Name] = true
		}
	}
	var list []ri.Violation
	for _, violation := range all.Items {
		if own[violation.Source] || own[violation.Target] {
			list = append(list, violation)
		}
	}
	return list
}
