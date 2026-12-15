package toolset

import "multi_agent/internal/tools"

// Definitions returns what the model is told about every tool of a
// project, sorted by name: for PROMPTS.md and the prompt hash.
func Definitions() []tools.Definition {
	return catalogFor(nil, nil).Definitions()
}
