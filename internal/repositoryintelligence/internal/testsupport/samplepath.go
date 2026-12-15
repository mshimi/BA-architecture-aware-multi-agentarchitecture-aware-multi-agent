package testsupport

import (
	"os"
	"os/exec"
	"strings"
	"testing"
)

// requireVariable makes missing samples fail instead of skip:
// RI_SAMPLES=require go test ./internal/repositoryintelligence/...
const requireVariable = "RI_SAMPLES"

// SamplePath prefers a snapshot in test-projects within the current Go
// module. Otherwise it checks the external clone at the pinned commit and
// requires its tracked files to be unchanged.
//
// When neither source is available the test is skipped, so the
// tests also run elsewhere. With RI_SAMPLES=require it fails instead: on
// this machine the sample tests must really run. An external clone at another
// commit, or with changed files, always fails: its results would not match
// the goldens.
func SamplePath(t testing.TB, name string) string {
	t.Helper()
	sample, found := sampleNamed(name)
	if !found {
		t.Fatalf("unknown sample %q", name)
	}
	if path, err := bundledSample(sample); err != nil {
		t.Fatalf("sample %s: %v", name, err)
	} else if path != "" {
		return path
	}
	if _, err := os.Stat(sample.Path); err != nil {
		if os.Getenv(requireVariable) == "require" {
			t.Fatalf("sample %s is not at %s (%s=require)", name, sample.Path, requireVariable)
		}
		t.Skipf("sample %s is not at %s; set %s=require to make this fail", name, sample.Path, requireVariable)
	}

	head, err := git(sample.Path, "rev-parse", "HEAD")
	if err != nil {
		t.Fatalf("sample %s: cannot read its commit: %v", name, err)
	}
	if !strings.HasPrefix(head, sample.Commit) {
		t.Fatalf("sample %s is at commit %s, want %s", name, head, sample.Commit)
	}
	changed, err := git(sample.Path, "status", "--porcelain", "--untracked-files=no")
	if err != nil {
		t.Fatalf("sample %s: cannot read its status: %v", name, err)
	}
	if changed != "" {
		t.Fatalf("sample %s has changed files:\n%s", name, changed)
	}
	return sample.Path
}

func sampleNamed(name string) (Sample, bool) {
	for _, sample := range samples {
		if sample.Name == name {
			return sample, true
		}
	}
	return Sample{}, false
}

// git runs a git command in a folder and returns its trimmed output.
func git(dir string, args ...string) (string, error) {
	output, err := exec.Command("git", append([]string{"-C", dir}, args...)...).Output()
	return strings.TrimSpace(string(output)), err
}
