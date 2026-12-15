package springmodulith

import (
	"context"
	"slices"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/testsupport"
)

// expectedModule is what Spring Modulith reports for one module.
type expectedModule struct {
	open            bool
	allowed         []string // nil when not restricted
	dependencies    []string
	exposed         int
	namedInterfaces []string
	endpoints       int
}

func checkSample(t *testing.T, sample string, want map[string]expectedModule) {
	t.Helper()
	path := testsupport.SamplePath(t, sample)

	result, err := analyze(context.Background(), path)
	if err != nil {
		t.Fatal(err)
	}

	if len(result.modules) != len(want) {
		t.Errorf("found %d modules, want %d", len(result.modules), len(want))
	}
	for _, module := range result.modules {
		expected, ok := want[module.Name]
		if !ok {
			t.Errorf("unexpected module %s", module.Name)
			continue
		}

		var dependencies []string
		for _, d := range module.Dependencies {
			dependencies = append(dependencies, d.Target)
		}
		var namedInterfaces []string
		for _, n := range module.NamedInterfaces {
			namedInterfaces = append(namedInterfaces, n.Name)
		}

		if module.Open != expected.open {
			t.Errorf("%s: open = %v", module.Name, module.Open)
		}
		if !slices.Equal(module.AllowedDependencies, expected.allowed) {
			t.Errorf("%s: allowed = %v, want %v", module.Name, module.AllowedDependencies, expected.allowed)
		}
		if !slices.Equal(dependencies, expected.dependencies) {
			t.Errorf("%s: dependencies = %v, want %v", module.Name, dependencies, expected.dependencies)
		}
		if len(module.ExposedTypes) != expected.exposed {
			t.Errorf("%s: %d exposed types, want %d", module.Name, len(module.ExposedTypes), expected.exposed)
		}
		if !slices.Equal(namedInterfaces, expected.namedInterfaces) {
			t.Errorf("%s: named interfaces = %v, want %v", module.Name, namedInterfaces, expected.namedInterfaces)
		}
		if len(module.Endpoints) != expected.endpoints {
			t.Errorf("%s: %d endpoints, want %d", module.Name, len(module.Endpoints), expected.endpoints)
		}
	}

	if len(result.violations) != 0 {
		t.Errorf("found %d violations, Spring Modulith finds 0", len(result.violations))
	}
}

func TestSampleSpringModulithWithDDD(t *testing.T) {
	checkSample(t, "spring-modulith-with-ddd", map[string]expectedModule{
		"borrow":      {dependencies: []string{"catalog", "useraccount"}, endpoints: 3},
		"catalog":     {exposed: 1, endpoints: 3},
		"useraccount": {exposed: 3, namedInterfaces: []string{"web"}},
	})
}

func TestSampleSpringModularMonolith(t *testing.T) {
	checkSample(t, "spring-modular-monolith", map[string]expectedModule{
		"catalog":       {dependencies: []string{"common"}, exposed: 2, endpoints: 11},
		"common":        {open: true, exposed: 1},
		"config":        {dependencies: []string{"users"}, exposed: 1},
		"inventory":     {dependencies: []string{"common", "orders"}, endpoints: 2},
		"notifications": {dependencies: []string{"orders"}},
		"orders": {
			allowed:         []string{"catalog", "users", "common"},
			dependencies:    []string{"catalog", "common", "users"},
			exposed:         11,
			namedInterfaces: []string{"order-models"},
			endpoints:       9,
		},
		"users": {exposed: 4, namedInterfaces: []string{"user-models"}, endpoints: 4},
	})
}

// meridian-erp (msiShariful/meridian-erp @ b56d2df) depends on Spring
// Modulith but sets spring.modulith.detection-strategy=explicitly-annotated
// without annotating any package. Spring Modulith then sees 0 modules, so it
// is not a modulith: this analyzer must say no, and the springboot monolith
// analyzer takes over (see the springboot package tests).
func TestSampleMeridianERPIsNotAModulith(t *testing.T) {
	path := testsupport.SamplePath(t, "meridian-erp")

	supported, err := New().Supports(context.Background(), path)
	if err != nil {
		t.Fatal(err)
	}
	if supported {
		t.Error("meridian-erp defines no modules and must not be analyzed as a modulith")
	}
}
