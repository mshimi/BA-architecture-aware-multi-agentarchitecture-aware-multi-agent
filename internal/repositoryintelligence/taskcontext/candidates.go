package taskcontext

import (
	"context"
	"fmt"
	"regexp"
	"slices"
	"sort"
	"strings"

	ri "multi_agent/internal/repositoryintelligence"
)

// candidate is a type the task points at.
type candidate struct {
	qualified string
	why       string
	rank      int
	methods   []string // methods of it the task names
	endpoints []string // endpoints of it the task names, e.g. "POST /api/orders"
}

var (
	wordPattern     = regexp.MustCompile(`[A-Za-z_][A-Za-z0-9_]*(\.[A-Za-z_][A-Za-z0-9_]*)*`)
	endpointPattern = regexp.MustCompile(`\b(GET|POST|PUT|PATCH|DELETE)\s+(/[^\s,;]*)`)
)

// candidates finds the types of the task, in the order of the ranking and,
// within a rank, of their first mention.
func (idx index) candidates(ctx context.Context, repo ri.RepositoryIntelligence, task string) []*candidate {
	var list []*candidate
	byName := map[string]*candidate{}
	add := func(qualified, why string, rank int) *candidate {
		if found, seen := byName[qualified]; seen {
			if rank < found.rank {
				found.rank, found.why = rank, why
			}
			return found
		}
		found := &candidate{qualified: qualified, why: why, rank: rank}
		byName[qualified] = found
		list = append(list, found)
		return found
	}

	var camelWords []string
	for _, word := range wordPattern.FindAllString(task, -1) {
		parts := strings.Split(word, ".")
		for i, part := range parts {
			// A type name, maybe followed by one of its methods.
			for _, qualified := range idx.bySimple[part] {
				found := add(qualified, "named in the task", 1)
				if i+1 < len(parts) && idx.hasMethod(qualified, parts[i+1]) {
					found.methods = appendNew(found.methods, parts[i+1])
				}
			}
			// A test class points at the type it tests: OrderServiceTest,
			// OrderServiceIT, OrderServiceTests → OrderService.
			for _, suffix := range []string{"Tests", "Test", "IT"} {
				tested := strings.TrimSuffix(part, suffix)
				if tested == part || tested == "" {
					continue
				}
				for _, qualified := range idx.bySimple[tested] {
					add(qualified, fmt.Sprintf("tested by %s named in the task", part), 2)
				}
				break
			}
			if isCamelCase(part) {
				camelWords = appendNew(camelWords, part)
			}
		}
	}

	// A method name in camelCase, e.g. placeHold. When the task names types,
	// it belongs to them: in the C2 pilot, "createOrder" of a named
	// OrderWebController also pulled in OrderService and OrdersApi, and
	// "findByCode" (the new name of a method) ProductRepository. Only a task
	// that names no type finds the types by the method name alone. Plain
	// words like "save" are never taken.
	var namedTypes []*candidate
	for _, found := range list {
		if found.rank == 1 {
			namedTypes = append(namedTypes, found)
		}
	}
	for _, part := range camelWords {
		if len(namedTypes) > 0 {
			for _, named := range namedTypes {
				if idx.hasMethod(named.qualified, part) {
					named.methods = appendNew(named.methods, part)
				}
			}
			continue
		}
		for _, qualified := range idx.byMethod[part] {
			found := add(qualified, fmt.Sprintf("has the method %s named in the task", part), 2)
			found.methods = appendNew(found.methods, part)
		}
	}

	for _, match := range endpointPattern.FindAllStringSubmatch(task, -1) {
		endpoints, err := repo.Endpoints(ctx, ri.Filter{Kinds: []string{match[1]}, Detail: ri.DetailFull})
		if err != nil {
			continue
		}
		for _, endpoint := range endpoints.Items {
			if endpoint.Path == match[2] {
				found := add(endpoint.Type, fmt.Sprintf("handles %s %s named in the task", match[1], match[2]), 2)
				found.methods = appendNew(found.methods, endpoint.Handler)
				found.endpoints = appendNew(found.endpoints, match[1]+" "+match[2])
			}
		}
	}

	// Keywords last: they find more, and less surely.
	for _, keyword := range keywords(task) {
		matched := 0
		for _, simple := range idx.simpleKeys {
			if matched == maxTypesPerKeyword {
				break
			}
			if strings.Contains(strings.ToLower(simple), keyword.lower) {
				for _, qualified := range idx.bySimple[simple] {
					add(qualified, fmt.Sprintf("its name contains %q from the task", keyword.word), 3)
				}
				matched++
			}
		}
	}

	sort.SliceStable(list, func(i, j int) bool { return list[i].rank < list[j].rank })
	return list
}

// maxTypesPerKeyword keeps a common word ("book") from filling the context.
const maxTypesPerKeyword = 4

func appendNew(list []string, value string) []string {
	if value == "" || slices.Contains(list, value) {
		return list
	}
	return append(list, value)
}
