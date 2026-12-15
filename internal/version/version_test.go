package version

import (
	"os"
	"path/filepath"
	"testing"
)

func TestPromptHash(t *testing.T) {
	prompts := []Prompt{{Name: "coder/instructions", Text: "Code."}, {Name: "tool/read_file", Text: "Reads a file."}}
	first := PromptHash(prompts)
	if first != PromptHash(prompts) || len(first) != 64 {
		t.Errorf("the hash is stable and hex: %s", first)
	}
	changed := []Prompt{{Name: "coder/instructions", Text: "Code well."}, prompts[1]}
	reordered := []Prompt{prompts[1], prompts[0]}
	if PromptHash(changed) == first || PromptHash(reordered) == first {
		t.Error("a changed text or order changes the hash")
	}
}

func TestConfigHash(t *testing.T) {
	settings := Settings{Budgets: map[string]Budget{"coder": {MaxSteps: 40, MaxTokens: 150_000}}, MaxRepairs: 1, MaxTestRuns: 5}
	first := ConfigHash(settings)
	if first != ConfigHash(settings) || len(first) != 64 {
		t.Errorf("the hash is stable and hex: %s", first)
	}
	settings.MaxTestRuns = 6
	if ConfigHash(settings) == first {
		t.Error("a changed limit changes the hash")
	}
}

func TestTaskSetHash(t *testing.T) {
	folder := t.TempDir()
	write := func(path, content string) {
		full := filepath.Join(folder, filepath.FromSlash(path))
		os.MkdirAll(filepath.Dir(full), 0o755)
		if err := os.WriteFile(full, []byte(content), 0o644); err != nil {
			t.Fatal(err)
		}
	}
	write("project.json", `{"commit":"abc"}`)
	write("M1/task.json", `{"id":"M1"}`)
	write("M1/hidden/src/test/java/X.java", "class X {}")
	write("README.md", "notes")
	before, err := TaskSetHash(folder)
	if err != nil {
		t.Fatal(err)
	}
	write("README.md", "other notes")
	if same, _ := TaskSetHash(folder); same != before {
		t.Error("the notes do not count")
	}
	write("M1/hidden/src/test/java/X.java", "class X { int y; }")
	if changed, _ := TaskSetHash(folder); changed == before {
		t.Error("a changed hidden test changes the hash")
	}
}
