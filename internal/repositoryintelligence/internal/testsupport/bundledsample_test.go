package testsupport

import (
	"path/filepath"
	"strings"
	"testing"
)

func TestBundledSampleTakesPrecedence(t *testing.T) {
	for _, language := range []string{"java", "go"} {
		t.Run(language, func(t *testing.T) {
			marker := "go.mod"
			if language == "java" {
				marker = "pom.xml"
			}
			root := WriteProject(t, map[string]string{
				"go.mod": "module example\n",
				"internal/nested/package/placeholder.txt": "nested package\n",
				"test-projects/bundled/" + marker:         "fixture\n",
			})
			// An existing but non-Git external folder must not be inspected.
			external := WriteProject(t, map[string]string{"changed.txt": "local work\n"})
			withSample(t, Sample{Name: "bundled", Language: language, Path: external, Commit: "not-a-commit"})
			t.Setenv(requireVariable, "require")
			t.Chdir(filepath.Join(root, "internal", "nested", "package"))
			r := &recorder{}
			want := filepath.Join(root, "test-projects", "bundled")
			if got := callSamplePath(r, "bundled"); got != want || r.failed != "" || r.skipped != "" {
				t.Fatalf("path %q, want %q; failed %q, skipped %q", got, want, r.failed, r.skipped)
			}
		})
	}
}

func TestBundledSampleRejectsIncompleteSnapshot(t *testing.T) {
	root := WriteProject(t, map[string]string{
		"go.mod":                             "module example\n",
		"test-projects/incomplete/README.md": "No Maven project\n",
	})
	withSample(t, Sample{Name: "incomplete", Language: "java", Path: "not-used"})
	t.Chdir(root)
	r := &recorder{}
	callSamplePath(r, "incomplete")
	if !strings.Contains(r.failed, "incomplete bundled sample") || r.skipped != "" {
		t.Fatalf("failed %q, skipped %q; want an incomplete-snapshot failure", r.failed, r.skipped)
	}
}

func TestBundledSampleStopsAtModuleBoundary(t *testing.T) {
	root := WriteProject(t, map[string]string{
		"go.mod":                          "module outer\n",
		"test-projects/outside/pom.xml":   "outer fixture\n",
		"nested/go.mod":                   "module nested\n",
		"nested/internal/placeholder.txt": "nested package\n",
	})
	t.Chdir(filepath.Join(root, "nested", "internal"))
	path, err := bundledSample(Sample{Name: "outside", Language: "java"})
	if err != nil || path != "" {
		t.Fatalf("must not use another module's fixture: path %q, error %v", path, err)
	}
}
