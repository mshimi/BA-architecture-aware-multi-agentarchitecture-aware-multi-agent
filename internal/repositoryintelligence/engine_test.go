package repositoryintelligence

import (
	"context"
	"errors"
	"strings"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/model"
)

// --- test doubles for the model interfaces ---

type fakeModule struct {
	name string
}

func (m fakeModule) Name() string                     { return m.name }
func (m fakeModule) BasePackage() string              { return "shop." + m.name }
func (m fakeModule) Open() bool                       { return false }
func (m fakeModule) Dependencies() []model.Dependency { return nil }
func (m fakeModule) ExposedTypes() []string           { return nil }

type fakeViolation struct {
	kind, source, target string
}

func (v fakeViolation) Kind() string    { return v.kind }
func (v fakeViolation) Source() string  { return v.source }
func (v fakeViolation) Target() string  { return v.target }
func (v fakeViolation) Message() string { return v.source + " -> " + v.target + ": " + v.kind }

type fakeKnowledge struct {
	modules    []model.Module
	violations []model.Violation
	warnings   []string
	methods    []model.Method
	endpoints  []model.Endpoint
	trace      model.Trace
	tests      []model.TestLink
}

func (k fakeKnowledge) Modules() []model.Module       { return k.modules }
func (k fakeKnowledge) Violations() []model.Violation { return k.violations }
func (k fakeKnowledge) Warnings() []string            { return k.warnings }
func (k fakeKnowledge) Methods() []model.Method       { return k.methods }
func (k fakeKnowledge) Endpoints() []model.Endpoint   { return k.endpoints }

func (k fakeKnowledge) TestsFor(model.MethodRef) ([]model.TestLink, error) { return k.tests, nil }

// Trace returns the prepared trace, started at the requested method.
func (k fakeKnowledge) Trace(method model.MethodRef, callers, callees int) model.Trace {
	trace := k.trace
	trace.Start.Type = method.Type
	trace.Start.Name = method.Method
	return trace
}

// FindMethods matches the end of "Type.method", like the real analyzers.
func (k fakeKnowledge) FindMethods(name string) []model.MethodRef {
	var result []model.MethodRef
	for _, method := range k.methods {
		full := method.Type + "." + method.Name
		if full == name || strings.HasSuffix(full, "."+name) {
			result = append(result, model.MethodRef{Type: method.Type, Method: method.Name})
		}
	}
	return result
}

// fakeAnalyzer supports the project when supports is true and returns the
// given knowledge or error from Analyze.
type fakeAnalyzer struct {
	name       string
	supports   bool
	monolith   bool // no module capabilities
	knowledge  model.Knowledge
	analyzeErr error
	analyses   int // how often Analyze ran
}

func (f *fakeAnalyzer) Name() string { return f.name }

func (f *fakeAnalyzer) Supports(ctx context.Context, projectPath string) (bool, error) {
	return f.supports, nil
}

func (f *fakeAnalyzer) Capabilities() model.Capabilities {
	capabilities := model.Capabilities{Endpoints: true, Traces: true, Tests: true}
	if !f.monolith {
		capabilities.Modules = true
		capabilities.Dependencies = true
		capabilities.ExposedTypes = true
		capabilities.Violations = true
	}
	return capabilities
}

func (f *fakeAnalyzer) Analyze(ctx context.Context, projectPath string) (model.Knowledge, error) {
	f.analyses++
	if f.analyzeErr != nil {
		return nil, f.analyzeErr
	}
	if f.knowledge == nil {
		return fakeKnowledge{}, nil
	}
	return f.knowledge, nil
}

func (f *fakeAnalyzer) Verify(ctx context.Context, projectPath string) ([]model.Violation, error) {
	return nil, nil
}

// --- tests ---

func TestInitializePicksFirstSupportingAnalyzer(t *testing.T) {
	notMine := &fakeAnalyzer{name: "go", supports: false}
	mine := &fakeAnalyzer{
		name:     "java",
		supports: true,
		knowledge: fakeKnowledge{modules: []model.Module{
			fakeModule{name: "order"},
			fakeModule{name: "payment"},
		}},
	}

	e := &engine{projectPath: "/project", analyzers: []model.Analyzer{notMine, mine}}

	result, err := e.Initialize(context.Background())
	if err != nil {
		t.Fatal(err)
	}
	if result.Analyzer != "java" {
		t.Errorf("chosen analyzer = %q, want java", result.Analyzer)
	}
	if result.Modules != 2 {
		t.Errorf("modules = %d, want 2", result.Modules)
	}
	if result.SnapshotID == "" {
		t.Error("snapshot id is empty")
	}
	if e.state != StateReady {
		t.Errorf("state = %q, want ready", e.state)
	}
	if e.analyzer != mine {
		t.Error("engine did not keep the chosen analyzer")
	}
}

func TestInitializeFailsWhenNoAnalyzerSupportsProject(t *testing.T) {
	e := &engine{projectPath: "/project", analyzers: []model.Analyzer{
		&fakeAnalyzer{name: "go", supports: false},
	}}

	_, err := e.Initialize(context.Background())
	if !errors.Is(err, ErrUnsupportedProject) {
		t.Fatalf("err = %v, want ErrUnsupportedProject", err)
	}
	if e.state != StateUnsupportedProject {
		t.Errorf("state = %q, want unsupported_project", e.state)
	}
}

func TestInitializeReportsAnalyzeError(t *testing.T) {
	e := &engine{projectPath: "/project", analyzers: []model.Analyzer{
		&fakeAnalyzer{name: "java", supports: true, analyzeErr: errors.New("compilation failed")},
	}}

	_, err := e.Initialize(context.Background())
	if err == nil {
		t.Fatal("expected an error")
	}
	if e.state != StateBlockedByBuild {
		t.Errorf("state = %q, want blocked_by_build", e.state)
	}
	if e.message != "compilation failed" {
		t.Errorf("message = %q", e.message)
	}
}

func TestStatusBeforeAndAfterInitialize(t *testing.T) {
	e := &engine{projectPath: "/project", state: StateInitializing, analyzers: []model.Analyzer{
		&fakeAnalyzer{name: "java", supports: true},
	}}
	ctx := context.Background()

	before, err := e.Status(ctx)
	if err != nil {
		t.Fatal(err)
	}
	if before.State != StateInitializing || before.SnapshotID != "" {
		t.Errorf("before = %+v, want initializing with empty snapshot", before)
	}

	if _, err := e.Initialize(ctx); err != nil {
		t.Fatal(err)
	}

	after, err := e.Status(ctx)
	if err != nil {
		t.Fatal(err)
	}
	if after.State != StateReady || after.SnapshotID == "" || after.Message != "" {
		t.Errorf("after = %+v, want ready with snapshot and no message", after)
	}
}
