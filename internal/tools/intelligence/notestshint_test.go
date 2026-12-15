package intelligence

import (
	"strings"
	"testing"

	ri "multi_agent/internal/repositoryintelligence"
)

func TestNoTestsHint(t *testing.T) {
	empty := ri.Result[ri.Test]{}
	if hint := noTestsHint(empty, riInput{Target: "ProductApi.getByCode"}); !strings.Contains(hint, "no test reaches ProductApi.getByCode") ||
		!strings.Contains(hint, "5 calls deep") || !strings.Contains(hint, "will not find more") {
		t.Errorf("no tests: %q", hint)
	}
	filtered := riInput{Target: "ProductApi.getByCode", Scope: riScope{Module: "orders"}}
	if hint := noTestsHint(empty, filtered); !strings.Contains(hint, "within this filter") {
		t.Errorf("no tests within a filter: %q", hint)
	}
	found := ri.Result[ri.Test]{Items: []ri.Test{{Class: "OrderTests"}}, Total: 1}
	if hint := noTestsHint(found, riInput{Target: "OrderService.place"}); hint != "" {
		t.Errorf("tests found, but a hint: %q", hint)
	}
	if hint := noTestsHint(ri.Result[ri.Method]{}, riInput{}); hint != "" {
		t.Errorf("another question, but a hint: %q", hint)
	}
}
