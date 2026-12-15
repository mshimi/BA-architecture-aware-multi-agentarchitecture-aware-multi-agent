package testsupport

import (
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestCanonicalJSONIgnoresListOrder(t *testing.T) {
	type item struct {
		Name  string
		Lines []int
	}
	a := []item{{"b", []int{3, 1}}, {"a", []int{2}}}
	b := []item{{"a", []int{2}}, {"b", []int{1, 3}}}
	textA, err := CanonicalJSON(a)
	if err != nil {
		t.Fatal(err)
	}
	textB, err := CanonicalJSON(b)
	if err != nil {
		t.Fatal(err)
	}
	if textA != textB {
		t.Errorf("same items in another order differ:\n%s\n%s", textA, textB)
	}

	c := []item{{"a", []int{2}}, {"b", []int{1, 4}}}
	textC, _ := CanonicalJSON(c)
	if textA == textC {
		t.Error("different items give the same text")
	}
}

// recorder stands in for *testing.T, to see whether SamplePath skips or
// fails. Skipf and Fatalf stop the call, like the real ones.
type recorder struct {
	testing.TB
	skipped, failed string
}

type stop struct{}

func (r *recorder) Helper() {}

func (r *recorder) Skipf(format string, args ...any) {
	r.skipped = fmt.Sprintf(format, args...)
	panic(stop{})
}

func (r *recorder) Fatalf(format string, args ...any) {
	r.failed = fmt.Sprintf(format, args...)
	panic(stop{})
}

// callSamplePath calls SamplePath with the recorder and catches its stop.
func callSamplePath(r *recorder, name string) (path string) {
	defer func() {
		if recovered := recover(); recovered != nil {
			if _, ok := recovered.(stop); !ok {
				panic(recovered)
			}
		}
	}()
	return SamplePath(r, name)
}

// withSample adds a sample for the length of a test.
func withSample(t *testing.T, sample Sample) {
	saved := samples
	samples = append(append([]Sample{}, samples...), sample)
	t.Cleanup(func() { samples = saved })
}

func TestSamplePathSkipsOrFailsWhenMissing(t *testing.T) {
	withSample(t, Sample{Name: "missing", Language: "go", Path: filepath.Join(t.TempDir(), "not-there"), Commit: "abc"})

	t.Setenv(requireVariable, "")
	r := &recorder{}
	callSamplePath(r, "missing")
	if r.skipped == "" || r.failed != "" {
		t.Errorf("without %s=require: skipped %q, failed %q; want a skip", requireVariable, r.skipped, r.failed)
	}

	t.Setenv(requireVariable, "require")
	r = &recorder{}
	callSamplePath(r, "missing")
	if r.failed == "" {
		t.Errorf("with %s=require the missing sample must fail", requireVariable)
	}
}

func TestSamplePathChecksCommitAndChanges(t *testing.T) {
	dir := t.TempDir()
	commit := func(args ...string) string {
		output, err := git(dir, args...)
		if err != nil {
			t.Fatalf("git %v: %v", args, err)
		}
		return output
	}
	commit("init", "-q")
	if err := os.WriteFile(filepath.Join(dir, "a.txt"), []byte("one\n"), 0o644); err != nil {
		t.Fatal(err)
	}
	commit("add", "a.txt")
	commit("-c", "user.name=test", "-c", "user.email=test@local", "commit", "-q", "-m", "first")
	head := commit("rev-parse", "HEAD")

	withSample(t, Sample{Name: "pinned", Language: "go", Path: dir, Commit: head[:7]})
	r := &recorder{}
	if path := callSamplePath(r, "pinned"); path != dir || r.failed != "" || r.skipped != "" {
		t.Fatalf("pinned sample: path %q, failed %q, skipped %q", path, r.failed, r.skipped)
	}

	// An untracked file is fine; a changed tracked file is not.
	if err := os.WriteFile(filepath.Join(dir, "notes.txt"), []byte("x"), 0o644); err != nil {
		t.Fatal(err)
	}
	r = &recorder{}
	if callSamplePath(r, "pinned"); r.failed != "" {
		t.Errorf("an untracked file must not fail: %s", r.failed)
	}
	if err := os.WriteFile(filepath.Join(dir, "a.txt"), []byte("two\n"), 0o644); err != nil {
		t.Fatal(err)
	}
	r = &recorder{}
	if callSamplePath(r, "pinned"); !strings.Contains(r.failed, "changed files") {
		t.Errorf("a changed tracked file must fail, got %q", r.failed)
	}

	withSample(t, Sample{Name: "other-commit", Language: "go", Path: dir, Commit: "0000000"})
	r = &recorder{}
	if callSamplePath(r, "other-commit"); !strings.Contains(r.failed, "want 0000000") {
		t.Errorf("another commit must fail, got %q", r.failed)
	}
}
