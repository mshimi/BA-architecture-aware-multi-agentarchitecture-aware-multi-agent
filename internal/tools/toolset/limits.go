package toolset

import "multi_agent/internal/tools"

// Limits returns every tool's output limit by name: for the config hash.
func Limits() map[string]tools.Limit {
	return catalogFor(nil, nil).Limits()
}
