package intelligence

import (
	"context"
	"fmt"
	"sort"

	ri "multi_agent/internal/repositoryintelligence"
)

// Snapshot is the module rules at one moment, in the units the gate
// compares (see tools.GateResult): Edges are the cyclic edges "a → b",
// Rules the other broken rules as "kind: source → target", Groups the
// cycle groups verbatim (the Repository Intelligence's cycle messages),
// Lines every violation as the evaluation's line. All four are sorted.
type Snapshot struct {
	Edges  []string
	Rules  []string
	Groups []string
	Lines  []string
}

// Snapshot analyzes the project again when files changed and takes the
// snapshot: the module graph for the cyclic edges, the violations for the
// rest.
func (g Gate) Snapshot(ctx context.Context) (Snapshot, error) {
	if _, err := g.Repo.Synchronize(ctx); err != nil {
		return Snapshot{}, err
	}
	modules, err := g.Repo.Modules(ctx, ri.Filter{Detail: ri.DetailSignatures})
	if err != nil {
		return Snapshot{}, err
	}
	graph := map[string][]string{}
	open := map[string]bool{}
	for _, module := range modules.Items {
		graph[module.Name] = module.Dependencies
		open[module.Name] = module.Open
	}
	violations, err := g.Repo.Violations(ctx, ri.Filter{Detail: ri.DetailFull})
	if err != nil {
		return Snapshot{}, err
	}

	snapshot := Snapshot{Edges: cyclicEdges(graph, open)}
	for _, violation := range violations.Items {
		// A cycle has no single target; its message names the modules.
		if violation.Target == "" {
			snapshot.Groups = append(snapshot.Groups, violation.Message)
			snapshot.Lines = append(snapshot.Lines, fmt.Sprintf("%s: %s: %s", violation.Kind, violation.Source, violation.Message))
			continue
		}
		snapshot.Rules = append(snapshot.Rules, fmt.Sprintf("%s: %s → %s", violation.Kind, violation.Source, violation.Target))
		snapshot.Lines = append(snapshot.Lines, fmt.Sprintf("%s: %s → %s: %s", violation.Kind, violation.Source, violation.Target, violation.Message))
	}
	sort.Strings(snapshot.Rules)
	sort.Strings(snapshot.Groups)
	sort.Strings(snapshot.Lines)
	return snapshot, nil
}
