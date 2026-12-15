package springmodulith

import (
	"context"
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"reflect"
	"sort"
	"strings"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/sources"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/endpoints"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/violations"
	"multi_agent/internal/repositoryintelligence/internal/testsupport"
)

// The regression test reruns the analyzer on the three Modulith projects and
// compares every result file with a saved baseline ("golden" files). Any
// semantic change in the output makes it fail and shows where. Checkout
// location and CRLF/LF source line endings are normalized for portability.
//
// The notjusttours golden files are bundled in testdata/golden/notjusttours.
// Other, optional samples keep their golden files next to their clones:
//
//	D:\programmierung\java\modulith-samples\golden\<project>\*.json
//
// After an intended change of the output, update them with:
//
//	UPDATE_GOLDEN=1 go test ./internal/repositoryintelligence/internal/java/springmodulith -run TestRegression
const goldenFolder = `D:\programmierung\java\modulith-samples\golden`

// regressionProjects are the samples with a golden folder, see
// testsupport.SamplePath.
var regressionProjects = []string{
	"notjusttours",
	"spring-modulith-with-ddd",
	"spring-modular-monolith",
}

// ignoredFields are left out of the comparison:
//   - GeneratedAt and Duration change on every run;
//   - Names, Extends, Implements, Fields, Calls, Locals and
//     SupertypeArguments were added to the sources after the baseline
//     was taken.
var ignoredFields = map[string]bool{
	"GeneratedAt": true,
	"Duration":    true,
	"Names":       true,
	"Extends":     true,
	"Implements":  true,
	"Fields":      true,
	"Calls":       true,
	"Locals":      true,

	"SupertypeArguments": true,
}

func TestRegression(t *testing.T) {
	update := os.Getenv("UPDATE_GOLDEN") == "1"

	for _, name := range regressionProjects {
		t.Run(name, func(t *testing.T) {
			path := testsupport.SamplePath(t, name)

			results := resultFiles(t, name, path)
			folder := goldenFolder
			if name == "notjusttours" {
				folder = filepath.Join("testdata", "golden")
			}

			for _, file := range sortedKeys(results) {
				goldenPath := filepath.Join(folder, name, file)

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

// resultFiles runs the analyzer and builds the same eight result files as
// the results folder. The keys are the file names.
func resultFiles(t *testing.T, name, path string) map[string]any {
	t.Helper()
	analyzer := New()
	ctx := context.Background()

	supported, err := analyzer.Supports(ctx, path)
	if err != nil {
		t.Fatal(err)
	}
	result, err := analyze(ctx, path)
	if err != nil {
		t.Fatal(err)
	}
	files, err := sources.Read(result.project.Java)
	if err != nil {
		t.Fatal(err)
	}

	foundViolations := result.violations
	if foundViolations == nil {
		foundViolations = []violations.Violation{}
	}
	warnings := result.warnings
	if warnings == nil {
		warnings = []string{}
	}

	type moduleEndpoint struct {
		Module string
		endpoints.Endpoint
	}
	endpoints := []moduleEndpoint{}
	for _, m := range result.modules {
		for _, e := range m.Endpoints {
			endpoints = append(endpoints, moduleEndpoint{Module: m.Name, Endpoint: e})
		}
	}

	methods := 0
	for _, f := range files {
		for _, typ := range f.Types {
			for _, method := range typ.Methods {
				if !method.Implicit { // written methods only, not record accessors or Lombok
					methods++
				}
			}
		}
	}

	p := result.project
	if filepath.Clean(p.Java.Root) != filepath.Clean(path) {
		t.Fatalf("analyzed root %q, want input path %q", p.Java.Root, path)
	}
	return map[string]any{
		"1-supports.json": map[string]any{
			"Analyzer":     analyzer.Name(),
			"Supported":    supported,
			"Capabilities": analyzer.Capabilities(),
		},
		"2-project.json": p.Java,
		"3-application.json": map[string]any{
			"ApplicationClass":      p.ApplicationClass,
			"ApplicationFile":       p.ApplicationFile,
			"BasePackage":           p.BasePackage,
			"SpringBootVersion":     p.SpringBootVersion,
			"SpringModulithVersion": p.SpringModulithVersion,
			"DetectionStrategy":     p.DetectionStrategy,
			"DetectionStrategyFile": p.DetectionStrategyFile,
		},
		"4-sources.json":    files,
		"5-modules.json":    result.modules,
		"6-endpoints.json":  endpoints,
		"7-violations.json": foundViolations,
		"8-summary.json": map[string]any{
			"Project":     name,
			"SourceFiles": len(files),
			"Methods":     methods,
			"Modules":     len(result.modules),
			"Endpoints":   len(endpoints),
			"Violations":  len(foundViolations),
			"Warnings":    warnings,
		},
	}
}

// compareJSON compares a golden file with a fresh value and returns the
// differences as readable lines, e.g.
//
//	[12].Dependencies[0].Target: golden "payment", now "orders"
func compareJSON(t *testing.T, golden []byte, value any) []string {
	t.Helper()

	var want any
	if err := json.Unmarshal(golden, &want); err != nil {
		t.Fatal(err)
	}

	// Turn the fresh value into the same plain JSON shape.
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
		for _, key := range sortedKeys(mergeKeys(wantMap, gotMap)) {
			// The top-level project root is checked against the input above.
			if ignoredFields[key] || (path == "" && key == "Root") {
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

	// Source fragments retain checkout line endings. Normalize only CRLF;
	// nonblank whitespace, escaped characters, order and semantic values still matter.
	if wantText, ok := want.(string); ok {
		if gotText, ok := got.(string); ok {
			want = strings.ReplaceAll(wantText, "\r\n", "\n")
			got = strings.ReplaceAll(gotText, "\r\n", "\n")
			if strings.HasSuffix(path, ".Arguments") || strings.HasSuffix(path, ".Parameters") {
				want = normalizeMaskedCommentLines(want.(string))
				got = normalizeMaskedCommentLines(got.(string))
			}
		}
	}
	if !reflect.DeepEqual(want, got) {
		*differences = append(*differences, fmt.Sprintf("%s: golden %v, now %v", path, short(want), short(got)))
	}
}

// normalizeMaskedCommentLines removes padding on empty lines in source
// fragments. The old comment masker replaced CR bytes with spaces before LF,
// leaving an extra space for CRLF checkouts. Text blocks are left untouched:
// their whitespace can be literal content, not masked comment padding.
func normalizeMaskedCommentLines(text string) string {
	if strings.Contains(text, `"""`) {
		return text
	}
	lines := strings.Split(text, "\n")
	for i, line := range lines {
		if strings.Trim(line, " \t") == "" {
			lines[i] = ""
		}
	}
	return strings.Join(lines, "\n")
}

func mergeKeys(a, b map[string]any) map[string]any {
	merged := map[string]any{}
	for key := range a {
		merged[key] = nil
	}
	for key := range b {
		merged[key] = nil
	}
	return merged
}

func sortedKeys[V any](m map[string]V) []string {
	keys := make([]string, 0, len(m))
	for key := range m {
		keys = append(keys, key)
	}
	sort.Strings(keys)
	return keys
}

// short keeps long values readable in the error output.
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
