package gomodules

import (
	"context"
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"reflect"
	"sort"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/golang/flow"
	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp"
	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp/endpoints"
	"multi_agent/internal/repositoryintelligence/internal/golang/gomodules/discovery"
	"multi_agent/internal/repositoryintelligence/internal/golang/gomodules/violations"
	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
	"multi_agent/internal/repositoryintelligence/internal/model"
	"multi_agent/internal/repositoryintelligence/internal/testsupport"
)

// The regression test reruns the Go analyzers on the six Go projects and
// compares every result file with a saved baseline ("golden" files).
//
// The golden files live next to the cloned samples:
//
//	D:\programmierung\go-samples\golden\<project>\*.json
//
// After an intended change of the output, update them with:
//
//	UPDATE_GOLDEN=1 go test ./internal/repositoryintelligence/internal/golang/gomodules -run TestRegression
const goldenFolder = `D:\programmierung\go-samples\golden`

// regressionProjects are the samples with a golden folder, see
// testsupport.SamplePath.
var regressionProjects = []string{
	"go-backend-architecture",
	"go-monolith-example",
	"golang-gin-realworld-example-app",
	"wild-workouts-go-ddd-example",
	"wtf",
	"go-rest-api",
}

// ignoredFields are left out of the comparison: Root is the folder on this
// machine.
var ignoredFields = map[string]bool{
	"Root": true,
}

func TestRegression(t *testing.T) {
	update := os.Getenv("UPDATE_GOLDEN") == "1"

	for _, name := range regressionProjects {
		t.Run(name, func(t *testing.T) {
			path := testsupport.SamplePath(t, name)
			results := resultFiles(t, name, path)
			for _, file := range sortedKeys(results) {
				goldenPath := filepath.Join(goldenFolder, name, file)
				if update {
					writeJSON(t, goldenPath, results[file])
					continue
				}
				golden, err := os.ReadFile(goldenPath)
				if err != nil {
					t.Fatalf("no golden file %s; create it with UPDATE_GOLDEN=1", goldenPath)
				}
				differences := compareJSON(t, golden, results[file])
				for i, difference := range differences {
					if i == 10 {
						t.Errorf("%s: ... and %d more differences", file, len(differences)-10)
						break
					}
					t.Errorf("%s: %s", file, difference)
				}
			}
		})
	}
}

// sourceFunc is a function as the result files show it.
type sourceFunc struct {
	ID        string
	Params    string
	Results   string
	File      string
	StartLine int
	EndLine   int
	Test      bool `json:",omitempty"`
	Generated bool `json:",omitempty"`
}

// sourceType is a type as the result files show it.
type sourceType struct {
	Name      string
	Kind      string
	File      string
	StartLine int
	Test      bool `json:",omitempty"`
	Generated bool `json:",omitempty"`
	Mock      bool `json:",omitempty"`
}

// sourcePackage is a package with its files.
type sourcePackage struct {
	Path  string
	Name  string
	Dir   string
	Files []string
}

// resultFiles runs the analyzer the engine would choose and builds the
// result files. The keys are the file names.
func resultFiles(t *testing.T, name, path string) map[string]any {
	t.Helper()
	ctx := context.Background()

	var analyzer model.Analyzer = New()
	modules := []discovery.Module{}
	foundViolations := []violations.Violation{}
	var code *gohttp.Code

	if supported, _ := analyzer.Supports(ctx, path); supported {
		result, err := analyze(ctx, path)
		if err != nil {
			t.Fatal(err)
		}
		code, modules, foundViolations = result.Code, result.modules, result.violations
		if foundViolations == nil {
			foundViolations = []violations.Violation{}
		}
	} else {
		analyzer = gohttp.New()
		loaded, err := gohttp.Load(ctx, path)
		if err != nil {
			t.Fatal(err)
		}
		code = loaded
	}

	program := code.Program()
	var packages []sourcePackage
	for _, pkg := range program.Packages {
		item := sourcePackage{Path: pkg.Path, Name: pkg.Name, Dir: pkg.Dir}
		for _, file := range pkg.Files {
			item.Files = append(item.Files, file.Path)
		}
		packages = append(packages, item)
	}
	var funcs []sourceFunc
	for _, fn := range program.Funcs() {
		funcs = append(funcs, sourceFunc{
			ID: flow.FuncID(fn), Params: fn.Params, Results: fn.Results, File: fn.File,
			StartLine: fn.StartLine, EndLine: fn.EndLine, Test: fn.Test, Generated: fn.Generated,
		})
	}
	var typeList []sourceType
	for _, typ := range program.Types() {
		typeList = append(typeList, sourceType{
			Name: typ.QualifiedName(), Kind: typ.Kind, File: typ.File, StartLine: typ.StartLine,
			Test: typ.Test, Generated: typ.Generated, Mock: loader.IsMock(typ),
		})
	}

	foundEndpoints := code.RawEndpoints()
	if foundEndpoints == nil {
		foundEndpoints = []endpoints.Endpoint{}
	}
	tests := code.TestIndex()
	production := 0
	for _, fn := range funcs {
		if !fn.Test {
			production++
		}
	}

	return map[string]any{
		"1-supports.json": map[string]any{
			"Analyzer":     analyzer.Name(),
			"Capabilities": analyzer.Capabilities(),
		},
		"2-project.json": program.Project,
		"3-sources.json": map[string]any{
			"Packages":  packages,
			"Types":     typeList,
			"Functions": funcs,
		},
		"4-modules.json":    modules,
		"5-endpoints.json":  foundEndpoints,
		"6-violations.json": foundViolations,
		"7-summary.json": map[string]any{
			"Project":             name,
			"Analyzer":            analyzer.Name(),
			"SourceFiles":         len(program.Project.SourceFiles),
			"TestFiles":           len(program.Project.TestFiles),
			"Packages":            len(packages),
			"Functions":           production,
			"Modules":             len(modules),
			"Endpoints":           len(foundEndpoints),
			"Violations":          len(foundViolations),
			"Tests":               len(tests.Tests()),
			"FunctionsWithTests":  len(tests.TestedFuncs()),
			"TypeErrorsInLibrary": program.Errors,
		},
	}
}

// compareJSON compares a golden file with a fresh value and returns the
// differences as readable lines.
func compareJSON(t *testing.T, golden []byte, value any) []string {
	t.Helper()
	var want any
	if err := json.Unmarshal(golden, &want); err != nil {
		t.Fatal(err)
	}
	data, err := json.Marshal(value)
	if err != nil {
		t.Fatal(err)
	}
	var got any
	if err := json.Unmarshal(data, &got); err != nil {
		t.Fatal(err)
	}
	var differences []string
	diffJSON("", want, got, &differences)
	return differences
}

// diffJSON walks two JSON values and records every place where they differ.
func diffJSON(path string, want, got any, differences *[]string) {
	wantMap, wantIsMap := want.(map[string]any)
	gotMap, gotIsMap := got.(map[string]any)
	if wantIsMap && gotIsMap {
		keys := map[string]any{}
		for key := range wantMap {
			keys[key] = nil
		}
		for key := range gotMap {
			keys[key] = nil
		}
		for _, key := range sortedKeys(keys) {
			if ignoredFields[key] {
				continue
			}
			wantValue, inWant := wantMap[key]
			gotValue, inGot := gotMap[key]
			switch {
			case !inGot:
				*differences = append(*differences, fmt.Sprintf("%s.%s: missing now", path, key))
			case !inWant:
				*differences = append(*differences, fmt.Sprintf("%s.%s: new field, not in golden", path, key))
			default:
				diffJSON(path+"."+key, wantValue, gotValue, differences)
			}
		}
		return
	}

	wantList, wantIsList := want.([]any)
	gotList, gotIsList := got.([]any)
	if wantIsList && gotIsList {
		if len(wantList) != len(gotList) {
			*differences = append(*differences, fmt.Sprintf("%s: golden has %d entries, now %d", path, len(wantList), len(gotList)))
		}
		for i := 0; i < len(wantList) && i < len(gotList); i++ {
			diffJSON(fmt.Sprintf("%s[%d]", path, i), wantList[i], gotList[i], differences)
		}
		return
	}

	if !reflect.DeepEqual(want, got) {
		*differences = append(*differences, fmt.Sprintf("%s: golden %v, now %v", path, short(want), short(got)))
	}
}

func sortedKeys[V any](m map[string]V) []string {
	keys := make([]string, 0, len(m))
	for key := range m {
		keys = append(keys, key)
	}
	sort.Strings(keys)
	return keys
}

func short(value any) string {
	text := fmt.Sprintf("%q", fmt.Sprint(value))
	if len(text) > 80 {
		return text[:77] + "..."
	}
	return text
}

func writeJSON(t *testing.T, path string, value any) {
	t.Helper()
	data, err := json.MarshalIndent(value, "", "  ")
	if err != nil {
		t.Fatal(err)
	}
	if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(path, append(data, '\n'), 0o644); err != nil {
		t.Fatal(err)
	}
}
