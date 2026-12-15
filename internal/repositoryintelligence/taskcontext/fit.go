package taskcontext

// estimateTokens estimates the tokens of a text, as the Repository
// Intelligence does for its answers: four characters a token.
func estimateTokens(text string) int {
	return (len(text) + 3) / 4
}

// fit leaves out items until the rendered context fits maxTokens, the
// lowest-ranked first (research plan §50): types only found by a keyword
// (the task does not name them), methods beyond three per type (source
// locations), violations, tests, modules around the task's modules, then
// the rest. It returns how many items it left out.
func (c *TaskContext) fit(maxTokens int) int {
	dropped := 0
	for maxTokens > 0 && estimateTokens(c.Render()) > maxTokens && c.dropOne() {
		dropped++
	}
	return dropped
}

// dropOne leaves out the lowest-ranked item; false when nothing is left
// that may go (the first type stays).
func (c *TaskContext) dropOne() bool {
	switch {
	case len(c.Types) > 1 && c.Types[len(c.Types)-1].rank == 3:
		c.Types = c.Types[:len(c.Types)-1]
	case c.trimMethods():
	case len(c.Violations) > 0:
		c.Violations = c.Violations[:len(c.Violations)-1]
	case len(c.Tests) > 0:
		c.Tests = c.Tests[:len(c.Tests)-1]
	case lastNeighbor(c.Modules) >= 0:
		i := lastNeighbor(c.Modules)
		c.Modules = append(c.Modules[:i], c.Modules[i+1:]...)
	case len(c.Modules) > 1:
		c.Modules = c.Modules[:len(c.Modules)-1]
	case len(c.Types) > 1:
		c.Types = c.Types[:len(c.Types)-1]
	default:
		return false
	}
	return true
}

// trimMethods leaves out the last method of the last type that lists more
// than three.
func (c *TaskContext) trimMethods() bool {
	for i := len(c.Types) - 1; i >= 0; i-- {
		if len(c.Types[i].Methods) > 3 {
			c.Types[i].Methods = c.Types[i].Methods[:len(c.Types[i].Methods)-1]
			c.Types[i].MoreMethods++
			return true
		}
	}
	return false
}

func lastNeighbor(modules []Module) int {
	for i := len(modules) - 1; i >= 0; i-- {
		if modules[i].neighbor {
			return i
		}
	}
	return -1
}
