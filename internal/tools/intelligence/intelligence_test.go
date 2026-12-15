package intelligence

import (
	"context"
	"encoding/json"
	"fmt"
	"os"
	"strings"
	"testing"

	ri "multi_agent/internal/repositoryintelligence"
	"multi_agent/internal/tools"
	"multi_agent/internal/tools/toolstest"
)

// fakeRepository answers like the Repository Intelligence and remembers
// what it was asked.
type fakeRepository struct {
	analyses int // how often Synchronize analyzed again
	stale    bool
	filter   ri.Filter
	target   string
	callers  int
	callees  int
	err      error

	violations []ri.Violation // what Violations answers
	modules    []ri.Module    // what Modules answers; one module "order" when empty
}

func (f *fakeRepository) Initialize(context.Context) (ri.InitResult, error) {
	return ri.InitResult{}, nil
}
func (f *fakeRepository) FilesChanged() { f.stale = true }

// Synchronize analyzes again when files changed, like the engine.
func (f *fakeRepository) Synchronize(context.Context) (ri.SyncResult, error) {
	if f.stale {
		f.analyses++
		f.stale = false
		return ri.SyncResult{Reanalyzed: true}, nil
	}
	return ri.SyncResult{}, nil
}
func (f *fakeRepository) Status(context.Context) (ri.Status, error) { return ri.Status{}, nil }

func (f *fakeRepository) Modules(_ context.Context, filter ri.Filter) (ri.Result[ri.Module], error) {
	f.filter = filter
	if len(f.modules) > 0 {
		return ri.Result[ri.Module]{Items: f.modules, Total: len(f.modules)}, f.err
	}
	return ri.Result[ri.Module]{Items: []ri.Module{{Name: "order"}}, Total: 1}, f.err
}

func (f *fakeRepository) Violations(_ context.Context, filter ri.Filter) (ri.Result[ri.Violation], error) {
	f.filter = filter
	return ri.Result[ri.Violation]{Items: f.violations, Total: len(f.violations)}, f.err
}

func (f *fakeRepository) Methods(_ context.Context, filter ri.Filter) (ri.Result[ri.Method], error) {
	f.filter = filter
	return ri.Result[ri.Method]{Items: []ri.Method{{Name: "place"}}, Total: 30, Truncated: true}, f.err
}

func (f *fakeRepository) Endpoints(_ context.Context, filter ri.Filter) (ri.Result[ri.Endpoint], error) {
	f.filter = filter
	return ri.Result[ri.Endpoint]{}, f.err
}

func (f *fakeRepository) Trace(_ context.Context, target string, callers, callees int, filter ri.Filter) (ri.TraceResult, error) {
	f.filter, f.target, f.callers, f.callees = filter, target, callers, callees
	return ri.TraceResult{Start: ri.Step{Name: "place"}}, f.err
}

func (f *fakeRepository) Tests(_ context.Context, target string, filter ri.Filter) (ri.Result[ri.Test], error) {
	f.filter, f.target = filter, target
	return ri.Result[ri.Test]{}, f.err
}

func TestRepositoryToolsPassTheArguments(t *testing.T) {
	repo := &fakeRepository{}
	catalog := tools.NewCatalog(Tools(repo)...)

	result := toolstest.Call(t, catalog, "ri_trace", `{"target":"POST /api/cart","callers":1,"callees":3,"kinds":["call"],"detail":"names","scope":{"module":"cart"}}`)
	if result.IsError || result.Content != `{"Start":{"Name":"place"},"Total":0,"Truncated":false}` {
		t.Errorf("ri_trace = %+v", result)
	}
	if repo.target != "POST /api/cart" || repo.callers != 1 || repo.callees != 3 {
		t.Errorf("trace asked for %q, %d, %d", repo.target, repo.callers, repo.callees)
	}
	want := ri.Filter{Scope: ri.Scope{Module: "cart"}, Kinds: []string{"call"}, Detail: ri.DetailNames, MaxTokens: defaultMaxTokens}
	if fmt.Sprint(repo.filter) != fmt.Sprint(want) {
		t.Errorf("filter = %+v, want %+v (with the default max_tokens)", repo.filter, want)
	}

	toolstest.Call(t, catalog, "ri_tests", `{"target":"OrderService.place","depth":2,"max_tokens":500}`)
	if repo.target != "OrderService.place" || repo.filter.Depth != 2 || repo.filter.MaxTokens != 500 {
		t.Errorf("tests asked for %q with %+v", repo.target, repo.filter)
	}
	// Without a depth, ri_tests looks testsDepth levels far, not at all of them.
	toolstest.Call(t, catalog, "ri_tests", `{"target":"OrderService.place"}`)
	if repo.filter.Depth != testsDepth || testsDepth != 3 {
		t.Errorf("default depth = %d", repo.filter.Depth)
	}
	// The other questions keep their defaults.
	toolstest.Call(t, catalog, "ri_trace", `{"target":"POST /api/cart"}`)
	if repo.filter.Depth != 0 {
		t.Errorf("ri_trace got a depth: %d", repo.filter.Depth)
	}
}

func TestRepositoryToolsSchemas(t *testing.T) {
	catalog := tools.NewCatalog(Tools(&fakeRepository{})...)
	definitions := catalog.Definitions(tools.CapabilityRepositoryIntelligence, tools.CapabilityArchitecture)
	var names []string
	for _, definition := range definitions {
		names = append(names, definition.Name)
	}
	if strings.Join(names, " ") != "ri_endpoints ri_methods ri_modules ri_tests ri_trace ri_violations" {
		t.Errorf("tools = %v", names)
	}
	// Each tool takes only its own arguments: ri_modules has no target.
	if result := toolstest.Call(t, catalog, "ri_modules", `{"target":"x"}`); !result.IsError || !strings.Contains(result.Content, `no argument "target"`) {
		t.Errorf("ri_modules with a target = %+v", result)
	}
	if result := toolstest.Call(t, catalog, "ri_trace", `{"callees":2}`); !result.IsError || !strings.Contains(result.Content, `"target" is required`) {
		t.Errorf("ri_trace without a target = %+v", result)
	}
}

func TestRepositoryToolsExplainErrorsAndCuts(t *testing.T) {
	repo := &fakeRepository{}
	catalog := tools.NewCatalog(Tools(repo)...)

	cut := toolstest.Call(t, catalog, "ri_methods", `{"scope":{"type":"OrderService"}}`)
	if !strings.Contains(cut.Content, "NOTE: the answer was cut: 1 of 30 items are shown") {
		t.Errorf("a cut answer should say so: %q", cut.Content)
	}

	cases := map[error]string{
		fmt.Errorf("%w: %q", ri.ErrNotFound, "Foo.bar"): "ri_methods or ri_endpoints with a scope",
		ri.ErrAmbiguous:      "qualified name",
		ri.ErrUnknownModule:  "ri_modules lists",
		ri.ErrNotSupported:   "use search_code and read_file",
		ri.ErrNotInitialized: "setup problem",
	}
	for err, want := range cases {
		repo.err = err
		if result := toolstest.Call(t, catalog, "ri_trace", `{"target":"Foo.bar"}`); !result.IsError || !strings.Contains(result.Content, want) {
			t.Errorf("error %v gives %+v, want a message with %q", err, result, want)
		}
	}
}

// TestRepositoryToolsOnASampleProject asks a real project, if it is there.
func TestRepositoryToolsOnASampleProject(t *testing.T) {
	path := `D:\programmierung\java\modulith-samples\spring-modulith-with-ddd`
	if _, err := os.Stat(path); err != nil {
		t.Skip("sample project not found")
	}
	repo := ri.New(path)
	if _, err := repo.Initialize(context.Background()); err != nil {
		t.Fatal(err)
	}
	catalog := tools.NewCatalog(Tools(repo)...)

	modules := toolstest.Call(t, catalog, "ri_modules", `{"detail":"names"}`)
	if modules.IsError || modules.Content != `{"Items":[{"Name":"borrow"},{"Name":"catalog"},{"Name":"useraccount"}],"Total":3,"Truncated":false}` {
		t.Errorf("modules = %+v", modules)
	}
	trace := toolstest.Call(t, catalog, "ri_trace", `{"target":"POST /borrow/holds","callees":2,"detail":"names"}`)
	var answer ri.TraceResult
	if err := json.Unmarshal([]byte(trace.Content), &answer); err != nil || answer.Start.Name != "holdBook" || len(answer.Callees) == 0 {
		t.Errorf("trace = %+v", trace)
	}
	tests := toolstest.Call(t, catalog, "ri_tests", `{"target":"POST /borrow/holds"}`)
	if tests.IsError || !strings.Contains(tests.Content, "placeHoldRestCall") {
		t.Errorf("tests = %+v", tests)
	}
	if missing := toolstest.Call(t, catalog, "ri_trace", `{"target":"Nothing.here"}`); !missing.IsError {
		t.Errorf("an unknown target should be an error: %+v", missing)
	}
}

func TestRepositoryToolsAnalyzeAgainAfterChanges(t *testing.T) {
	repo := &fakeRepository{}
	catalog := tools.NewCatalog(Tools(repo)...)

	toolstest.Call(t, catalog, "ri_modules", `{}`)
	if repo.analyses != 0 {
		t.Fatalf("no change, no new analysis: %d", repo.analyses)
	}
	repo.FilesChanged()
	toolstest.Call(t, catalog, "ri_modules", `{}`)
	toolstest.Call(t, catalog, "ri_methods", `{}`)
	if repo.analyses != 1 {
		t.Errorf("after a change the next question analyzes once: %d analyses", repo.analyses)
	}
}

func TestMaxTokensIsClamped(t *testing.T) {
	repo := &fakeRepository{}
	catalog := tools.NewCatalog(Tools(repo)...)
	result := toolstest.Call(t, catalog, "ri_modules", `{"max_tokens":20000}`)
	if repo.filter.MaxTokens != 5000 || !strings.Contains(result.Content, "NOTE: max_tokens above 5000 is reduced to 5000.") {
		t.Errorf("max tokens %d, answer %q", repo.filter.MaxTokens, result.Content)
	}
	toolstest.Call(t, catalog, "ri_modules", `{"max_tokens":3000}`)
	if repo.filter.MaxTokens != 3000 {
		t.Errorf("below the cap it stays: %d", repo.filter.MaxTokens)
	}
}

func TestViolationsIsTheArchitectureCheck(t *testing.T) {
	catalog := tools.NewCatalog(Tools(&fakeRepository{})...)
	definitions := catalog.Definitions(tools.CapabilityArchitecture)
	if len(definitions) != 1 || definitions[0].Name != "ri_violations" {
		t.Errorf("the architecture capability is ri_violations alone: %+v", definitions)
	}
}
