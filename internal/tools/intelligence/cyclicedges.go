package intelligence

import "sort"

// cyclicEdges returns the edges of the module graph that lie on a cycle, as
// "a → b", sorted: a module a that uses b, where b reaches a again. graph
// maps every module to the modules it uses; open names the open modules,
// which Spring Modulith leaves out of its cycle detection, so an edge from
// or to one is never cyclic here either (notjusttours' shared module uses
// currency and language, which use it back). Removing or adding one
// dependency changes several cyclic edges as a rule, because the other
// edges of the cycle stop or start being cyclic too; that is why the gate
// counts edges and never dependencies.
func cyclicEdges(graph map[string][]string, open map[string]bool) []string {
	closed := map[string][]string{}
	for from, targets := range graph {
		if open[from] {
			continue
		}
		for _, to := range targets {
			if !open[to] {
				closed[from] = append(closed[from], to)
			}
		}
	}
	var edges []string
	for from, targets := range closed {
		for _, to := range targets {
			if reaches(closed, to, from) {
				edges = append(edges, from+" → "+to)
			}
		}
	}
	sort.Strings(edges)
	return edges
}

// reaches says whether from reaches to over one or more dependencies.
func reaches(graph map[string][]string, from, to string) bool {
	seen := map[string]bool{}
	queue := []string{from}
	for len(queue) > 0 {
		name := queue[0]
		queue = queue[1:]
		if name == to {
			return true
		}
		if seen[name] {
			continue
		}
		seen[name] = true
		queue = append(queue, graph[name]...)
	}
	return false
}
