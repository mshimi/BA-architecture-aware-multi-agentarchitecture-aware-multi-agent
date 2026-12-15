package benchmark

import (
	"encoding/json"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestReadReportAndStages(t *testing.T) {
	root := t.TempDir()
	if lines, err := ReadReport(root); lines != nil || err != nil {
		t.Errorf("no file: %v %v", lines, err)
	}
	path := filepath.Join(root, "target", "benchmark-report.jsonl")
	os.MkdirAll(filepath.Dir(path), 0o755)
	content := `{"kind":"stage","class":"BenchmarkZ1ABehaviorTests","method":"p4_figuresReachTheCard","stage":"fixture established"}
{"kind":"stage","class":"BenchmarkZ1ABehaviorTests","method":"p4_figuresReachTheCard","stage":"operation attempted"}
{"kind":"stage","class":"BenchmarkZ1ABehaviorTests","method":"p5_changesRefreshTheCard","stage":"fixture established"}

{"kind":"report","class":"BenchmarkZ1AModulithTests","name":"R1","data":{"direction":"original"}}
`
	os.WriteFile(path, []byte(content), 0o644)
	lines, err := ReadReport(root)
	if err != nil || len(lines) != 4 {
		t.Fatalf("lines %d, err %v", len(lines), err)
	}
	if got := LastStage(lines, "BenchmarkZ1ABehaviorTests", "p4_figuresReachTheCard"); got != StageOperation {
		t.Errorf("p4 reached %q", got)
	}
	if got := LastStage(lines, "BenchmarkZ1ABehaviorTests", "p5_changesRefreshTheCard"); got != StageFixture {
		t.Errorf("p5 reached %q", got)
	}
	if got := LastStage(lines, "BenchmarkZ1ABehaviorTests", "p6_x"); got != "" || StageRank(got) != 0 {
		t.Errorf("no stage: %q", got)
	}
	var data map[string]string
	json.Unmarshal(lines[3].Data, &data)
	if lines[3].Kind != "report" || lines[3].Name != "R1" || data["direction"] != "original" {
		t.Errorf("report line: %+v", lines[3])
	}

	os.WriteFile(path, []byte(content+"not json\n"), 0o644)
	if _, err := ReadReport(root); err == nil || !strings.Contains(err.Error(), "line 6") {
		t.Errorf("a bad line names its number: %v", err)
	}
	if err := RemoveReport(root); err != nil {
		t.Fatal(err)
	}
	if err := RemoveReport(root); err != nil {
		t.Errorf("removing twice is fine: %v", err)
	}
}

func TestPropertyOfAndBehaviourClass(t *testing.T) {
	cases := map[string]string{"p4_figuresReachTheCard": "P4", "p1_noViolations": "P1", "p12_x": "P12", "px_y": "", "placesOrder": "", "p4": ""}
	for method, want := range cases {
		if got := PropertyOf(method); got != want {
			t.Errorf("PropertyOf(%q) = %q, want %q", method, got, want)
		}
	}
	if !IsBehaviourClass("com.example.demo.BenchmarkZ1ABehaviorTests") || IsBehaviourClass("com.example.demo.BenchmarkZ1AModulithTests") {
		t.Error("the naming convention decides")
	}
}

func TestDiagnosticExpectationCheck(t *testing.T) {
	expectation := DiagnosticExpectation{ContextStarted: true, ModulesAbsent: []string{"review"}, FiguresNonZero: true}
	fits := json.RawMessage(`{"context_started":true,"modules_in_context":["catalog","shared"],"figures_observed":{"reviewCount":3,"averageRating":4.33}}`)
	if got := expectation.Check(fits); got != "" {
		t.Errorf("fits, got %q", got)
	}
	present := json.RawMessage(`{"context_started":true,"modules_in_context":["catalog","review"],"figures_observed":{"reviewCount":3}}`)
	if got := expectation.Check(present); !strings.Contains(got, "review is in the context") {
		t.Errorf("got %q", got)
	}
	zero := json.RawMessage(`{"context_started":true,"modules_in_context":["catalog"],"figures_observed":{"reviewCount":0}}`)
	if got := expectation.Check(zero); !strings.Contains(got, "figures non-zero: false") {
		t.Errorf("got %q", got)
	}
	if got := expectation.Check(json.RawMessage(`{"context_started":false,"error":"boom"}`)); !strings.Contains(got, "context started: false") {
		t.Errorf("got %q", got)
	}
}

func TestLoadTaskReadsThePropertyFields(t *testing.T) {
	folder := t.TempDir()
	os.WriteFile(filepath.Join(folder, "task.json"), []byte(`{"id":"Z1A","task":"x","solution_patch":"solution.patch","hidden_tests":"hidden",
		"properties":["P1","P3","P4","P5","P6"],"flaky":["OrderTest#slow"],
		"wrong_solutions":"wrong","wrong_solutions_caught_by":{"event-dropped":["BenchmarkZ1ABehaviorTests#p5_changesRefreshTheCard"]},
		"alternatives":"alternatives","diagnostic":"diagnostic","diagnostic_test":"BenchmarkZ1Diagnostic","diagnostic_patches":"diagnostic-patches",
		"diagnostic_expected":{"tables":{"context_started":true,"modules_absent":["review"],"figures_non_zero":true}}}`), 0o644)
	task, err := LoadTask(folder)
	if err != nil {
		t.Fatal(err)
	}
	if task.Folder != folder || len(task.Properties) != 5 || task.Flaky[0] != "OrderTest#slow" ||
		task.WrongSolutionsCaughtBy["event-dropped"][0] != "BenchmarkZ1ABehaviorTests#p5_changesRefreshTheCard" ||
		task.DiagnosticTest != "BenchmarkZ1Diagnostic" || !task.DiagnosticExpected["tables"].FiguresNonZero {
		t.Errorf("task: %+v", task)
	}
}
