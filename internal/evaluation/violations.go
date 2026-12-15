package evaluation

import (
	"context"

	"multi_agent/internal/tools/intelligence"
)

// Violations returns the broken architecture rules now; call it before the
// task, and Evaluate compares. It asks the same way as the gate of the
// agent loop (intelligence.Gate), so both say the same thing.
func (e Evaluator) Violations(ctx context.Context) ([]string, error) {
	return intelligence.Gate{Repo: e.Repo}.Violations(ctx)
}
