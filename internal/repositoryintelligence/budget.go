package repositoryintelligence

import (
	"encoding/json"
)

// charsPerToken estimates the size of a prompt: about 4 characters of JSON
// make one token.
const charsPerToken = 4

// cut applies Limit and MaxTokens to a list of items that passed the other
// filters.
func cut[T any](items []T, filter Filter) Result[T] {
	result := Result[T]{Items: items, Total: len(items)}

	if filter.Limit > 0 && len(result.Items) > filter.Limit {
		result.Items = result.Items[:filter.Limit]
		result.Truncated = true
	}
	if filter.MaxTokens > 0 {
		fitting := countFitting(result.Items, filter.MaxTokens)
		if fitting < len(result.Items) {
			result.Items = result.Items[:fitting]
			result.Truncated = true
		}
	}
	return result
}

// countFitting returns how many items from the start fit into the tokens.
func countFitting[T any](items []T, maxTokens int) int {
	used := 0
	for i, item := range items {
		used += estimateTokens(item)
		if used > maxTokens {
			return i
		}
	}
	return len(items)
}

// estimateTokens estimates the size of a value as JSON.
func estimateTokens(value any) int {
	data, err := json.Marshal(value)
	if err != nil {
		return 0
	}
	return len(data)/charsPerToken + 1
}

// atLeast reports whether a detail shows at least as much as the given
// level. Empty means full; an unknown detail shows nothing.
func atLeast(detail, level Detail) bool {
	order := map[Detail]int{DetailNames: 1, DetailSignatures: 2, DetailFull: 3, "": 3}
	return order[detail] >= order[level]
}
