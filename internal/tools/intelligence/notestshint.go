package intelligence

import (
	"fmt"

	ri "multi_agent/internal/repositoryintelligence"
)

// noTestsHint explains an empty answer of ri_tests, so the model does not
// search for tests by hand to make sure: the Repository Intelligence has
// already followed every test. It returns "" for any other answer.
func noTestsHint(answer any, input riInput) string {
	tests, ok := answer.(ri.Result[ri.Test])
	if !ok || tests.Total > 0 {
		return ""
	}
	filtered := input.Scope != (riScope{}) || len(input.Kinds) > 0 || input.Depth > 0
	if filtered {
		return fmt.Sprintf("NOTE: no test within this filter reaches %s. Ask again without scope, kinds and depth "+
			"to see every test that reaches it.", input.Target)
	}
	return fmt.Sprintf("NOTE: no test reaches %s. The Repository Intelligence followed every test of the project up to %d calls deep, "+
		"also through other classes and through HTTP requests to the endpoints; a test that only mocks or names the code does not reach it. "+
		"Searching for tests by hand will not find more, except a test that reaches the code through reflection or a server "+
		"started outside the test. Plan a new test if the change needs one.", input.Target, ri.MaxTestLevel)
}
