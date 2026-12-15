package manager

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"reflect"
	"slices"
	"strings"
	"testing"
	"time"

	"multi_agent/internal/agents"
	"multi_agent/internal/llm"
	"multi_agent/internal/orchestration"
	"multi_agent/internal/persistence/runstore"
	"multi_agent/internal/tools"
	"multi_agent/internal/tools/toolset"
	"multi_agent/internal/tools/toolstest"
)

// Only model answers are scripted. Runtime, tools, scheduler, tests and storage are real.
type teamStep struct {
	role, tool, arguments string
	messageContains       string
	resultContains        string
}
type teamModel struct {
	steps   []teamStep
	next    int
	problem string
}

func (m *teamModel) Complete(ctx context.Context, request llm.Request) (llm.Response, error) {
	if m.next >= len(m.steps) {
		return llm.Response{}, errors.New("unexpected extra model call")
	}
	step := m.steps[m.next]
	m.next++
	role := RoleName
	switch request.System {
	case agents.Coder.Instructions:
		role = agents.Coder.Name
	case agents.Tester.Instructions:
		role = agents.Tester.Name
	case instructions:
	default:
		return llm.Response{}, errors.New("unexpected role instructions")
	}
	fail := func(message string) (llm.Response, error) {
		m.problem = message
		return llm.Response{}, errors.New(message)
	}
	if role != step.role {
		return fail(fmt.Sprintf("step %d: got role %s, want %s", m.next, role, step.role))
	}
	if step.messageContains != "" && !strings.Contains(request.Messages[0].Text, step.messageContains) {
		return fail("missing handoff context: " + step.messageContains)
	}
	for _, tool := range request.Tools {
		if role == RoleName && (tool.Name == "apply_patch" || tool.Name == "run_tests" || tool.Name == "run_command") {
			return fail("manager has a write or execution tool: " + tool.Name)
		}
		if role == agents.Tester.Name && tool.Name == "apply_patch" {
			return fail("tester has a direct write tool")
		}
	}
	if step.resultContains != "" {
		last := request.Messages[len(request.Messages)-1]
		if len(last.ToolResults) != 1 || last.ToolResults[0].IsError ||
			!strings.Contains(last.ToolResults[0].Content, step.resultContains) {
			return fail(fmt.Sprintf("want tool result containing %q, got %+v", step.resultContains, last))
		}
	}
	return llm.Response{
		Message: llm.Message{Role: llm.RoleAssistant, ToolCalls: []llm.ToolCall{{
			ID: fmt.Sprintf("call-%d", m.next), Name: step.tool, Arguments: json.RawMessage(step.arguments),
		}}},
		StopReason: llm.StopToolUse,
		Usage:      llm.Usage{InputTokens: 10, OutputTokens: 2},
	}, nil
}

// workspaceProject demonstrates the caller's adapter for plan validation.
type workspaceProject struct{ workspace *tools.Workspace }

func (p workspaceProject) Java() bool { return false }
func (p workspaceProject) IsFile(path string) (bool, string) {
	absolute, refused := p.workspace.Resolve(path)
	if refused != "" {
		return false, refused
	}
	info, err := os.Stat(absolute)
	if os.IsNotExist(err) {
		return false, ""
	}
	if err != nil {
		return false, err.Error()
	}
	return !info.IsDir(), ""
}

func TestManagerCoderTesterWithProjectTools(t *testing.T) {
	for _, needsRepair := range []bool{false, true} {
		t.Run(fmt.Sprintf("repair_%v", needsRepair), func(t *testing.T) {
			workspace := toolstest.Workspace(t, map[string]string{
				"go.mod":        "module fixture\n\ngo 1.20\n",
				"value.go":      "package fixture\n\nfunc Value() int { return 0 }\n",
				"value_test.go": "package fixture\n\nimport \"testing\"\n\nfunc TestValue(t *testing.T) { if got := Value(); got != 2 { t.Fatalf(\"Value() = %d, want 2\", got) } }\n",
			})
			plan := strings.ReplaceAll(twoTasks, "CirculationDesk.java", "value.go")
			plan = strings.ReplaceAll(plan, "com.lib.CirculationDeskTest", "TestValue")
			plan = strings.ReplaceAll(plan, "\"modularity_tests\":true", "\"modularity_tests\":false")
			plan = strings.ReplaceAll(plan, "Add DESK.", "Set Value to 2.")
			plan = strings.ReplaceAll(plan, "Run the desk tests.", "Run TestValue.")
			model := &teamModel{}
			addRound := func(before, after string, fails bool, repair bool) {
				repairContext := ""
				if repair {
					repairContext = "TestValue: Value() = 1, want 2"
				}
				patch, err := json.Marshal(map[string]any{"edits": []map[string]string{{
					"path": "value.go", "old_text": "return " + before, "new_text": "return " + after,
				}}})
				if err != nil {
					t.Fatal(err)
				}
				result := "{\"status\":\"passed\",\"summary\":\"Value check passed.\",\"tests_run\":[\"TestValue\"]}"
				observed := "1 tests (go): 1 passed, 0 failed"
				if fails {
					result = "{\"status\":\"failed\",\"summary\":\"Value is incorrect.\",\"tests_run\":[\"TestValue\"],\"failures\":[\"TestValue: Value() = 1, want 2\"]}"
					observed = "1 tests (go): 0 passed, 1 failed"
				}
				model.steps = append(model.steps,
					teamStep{role: RoleName, tool: "read_file", arguments: "{\"path\":\"value.go\"}", messageContains: repairContext},
					teamStep{role: RoleName, tool: "finish", arguments: plan, resultContains: "return " + before},
					teamStep{role: "coder", tool: "read_file", arguments: "{\"path\":\"value.go\"}", messageContains: "value.go"},
					teamStep{role: "coder", tool: "apply_patch", arguments: string(patch), resultContains: "return " + before},
					teamStep{role: "coder", tool: "read_file", arguments: "{\"path\":\"value.go\"}"},
					teamStep{role: "coder", tool: "finish", arguments: "{\"status\":\"done\",\"summary\":\"Updated Value.\",\"changed_files\":[\"value.go\"]}", resultContains: "return " + after},
					teamStep{role: "tester", tool: "run_tests", arguments: "{\"tests\":[\"TestValue\"],\"timeout_seconds\":60}", messageContains: "Updated Value."},
					teamStep{role: "tester", tool: "finish", arguments: result, resultContains: observed},
				)
			}
			if needsRepair {
				addRound("0", "1", true, false)
				addRound("1", "2", false, true)
			} else {
				addRound("0", "2", false, false)
			}

			runtime := agents.New(model, toolset.ForProject(workspace, nil))
			store := runstore.New(t.TempDir())
			policy := orchestration.DefaultPolicy
			policy.Retries = 0
			runner := orchestration.New(runtime, workerRoles, policy, store)
			var started []string
			runner.OnTask = func(task orchestration.TaskRun) {
				if task.State == orchestration.TaskRunning {
					started = append(started, task.Role)
				}
			}
			config := DefaultConfig
			config.Project = workspaceProject{workspace}
			ctx, cancel := context.WithTimeout(context.Background(), 2*time.Minute)
			defer cancel()
			report := New(runtime, runner, config).Handle(ctx, UserTask{ID: "value", Description: "Make Value return 2."})
			rounds := 1
			if needsRepair {
				rounds = 2
			}
			if report.Status != StatusDone || len(report.Runs) != rounds || len(report.Plans) != rounds ||
				len(report.Planning) != rounds || model.next != len(model.steps) || model.problem != "" {
				t.Fatalf("status %s: %s; runs %d, plans %d, calls %d/%d; script: %s",
					report.Status, report.Problem, len(report.Runs), len(report.Plans), model.next, len(model.steps), model.problem)
			}
			expectedOrder := []string{"coder", "tester"}
			if needsRepair {
				expectedOrder = append(expectedOrder, "coder", "tester")
			}
			if !slices.Equal(started, expectedOrder) {
				t.Errorf("task order: %v", started)
			}
			content, err := os.ReadFile(filepath.Join(workspace.Root(), "value.go"))
			if err != nil || !strings.Contains(string(content), "return 2") {
				t.Fatalf("final file: %s, %v", content, err)
			}
			if report.Usage.InputTokens != model.next*10 || report.Usage.OutputTokens != model.next*2 {
				t.Errorf("total usage: %+v", report.Usage)
			}
			if needsRepair && agents.ResultStatus(report.Runs[0].Tasks[1].Outcome.Result) != agents.ResultFailed {
				t.Error("first run must preserve the failed test report")
			}
			for _, run := range report.Runs {
				saved, err := store.Load(run.ID)
				if err != nil || saved.Status != orchestration.RunSucceeded || len(saved.Tasks) != 2 {
					t.Fatalf("saved run: %+v, %v", saved, err)
				}
				if saved.Tasks[1].Outcome == nil {
					t.Fatal("saved tester outcome is missing")
				}
				var got, want agents.TestReport
				if err := json.Unmarshal(saved.Tasks[1].Outcome.Result, &got); err != nil {
					t.Fatal(err)
				}
				if err := json.Unmarshal(run.Tasks[1].Outcome.Result, &want); err != nil {
					t.Fatal(err)
				}
				if !reflect.DeepEqual(got, want) {
					t.Errorf("saved tester report: %+v; want %+v", got, want)
				}
			}
		})
	}
}
