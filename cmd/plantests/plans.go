package main

import (
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strings"

	"multi_agent/internal/llm"
)

// A planning is one conversation of the manager that ended in a plan: the
// first planning, the planning after the arbiter answered, or a repair.
type planning struct {
	Name     string // "plan", "plan-arbiter", "repair-1", ...
	Messages []llm.Message
}

// readPlannings reads the manager's conversations of a task folder in the
// order they happened: the plan, the plan after the arbiter, the repairs.
func readPlannings(folder string) ([]planning, error) {
	names := []string{"plan", "plan-arbiter"}
	repairs, err := filepath.Glob(filepath.Join(folder, "repair-*.messages.json"))
	if err != nil {
		return nil, err
	}
	sort.Slice(repairs, func(i, j int) bool { return repairNumber(repairs[i]) < repairNumber(repairs[j]) })
	for _, path := range repairs {
		names = append(names, strings.TrimSuffix(filepath.Base(path), ".messages.json"))
	}
	var plannings []planning
	for _, name := range names {
		data, err := os.ReadFile(filepath.Join(folder, name+".messages.json"))
		if os.IsNotExist(err) {
			continue
		}
		if err != nil {
			return nil, err
		}
		var messages []llm.Message
		if err := json.Unmarshal(data, &messages); err != nil {
			return nil, fmt.Errorf("%s: %w", name, err)
		}
		plannings = append(plannings, planning{Name: name, Messages: messages})
	}
	return plannings, nil
}

func repairNumber(path string) int {
	var n int
	fmt.Sscanf(strings.TrimPrefix(filepath.Base(path), "repair-"), "%d", &n)
	return n
}

// acceptedFinish is the last finish call the harness accepted, and the
// index of the message that holds it; ok is false when there is none.
func acceptedFinish(messages []llm.Message) (call llm.ToolCall, index int, ok bool) {
	refused := map[string]bool{}
	answered := map[string]bool{}
	for _, message := range messages {
		for _, result := range message.ToolResults {
			answered[result.CallID] = true
			refused[result.CallID] = result.IsError
		}
	}
	for i, message := range messages {
		for _, c := range message.ToolCalls {
			if c.Name == "finish" && answered[c.ID] && !refused[c.ID] {
				call, index, ok = c, i, true
			}
		}
	}
	return call, index, ok
}

// A plannedTest is a test class a plan names.
type plannedTest struct {
	Name   string   // as the plan writes it, the first time
	Simple string   // the simple class name
	Places []string // tests, expected_output, tests_reaching, modularity_tests
}

// planText is what a plan says, decoded leniently: a model sometimes writes
// a string where an object belongs, and that part is skipped, not fatal.
type planText struct {
	Tests   []plannedTest
	Reasons []string // the sentences about tests in interpretation, assumptions and the tasks' context
}

func readPlan(arguments json.RawMessage) planText {
	var fields map[string]json.RawMessage
	if json.Unmarshal(arguments, &fields) != nil {
		return planText{}
	}
	var plan planText
	add := func(name, place string) {
		simple := simpleName(name)
		if simple == "" {
			return
		}
		for i := range plan.Tests {
			if plan.Tests[i].Simple == simple {
				if !contains(plan.Tests[i].Places, place) {
					plan.Tests[i].Places = append(plan.Tests[i].Places, place)
				}
				return
			}
		}
		plan.Tests = append(plan.Tests, plannedTest{Name: name, Simple: simple, Places: []string{place}})
	}
	for _, name := range strings_(fields["tests"]) {
		add(name, "tests")
	}
	var texts []string
	var interpretation string
	if json.Unmarshal(fields["interpretation"], &interpretation) == nil {
		texts = append(texts, interpretation)
	}
	texts = append(texts, strings_(fields["assumptions"])...)
	var tasks []json.RawMessage
	json.Unmarshal(fields["tasks"], &tasks)
	for _, raw := range tasks {
		var task struct {
			Context        string          `json:"context"`
			ExpectedOutput json.RawMessage `json:"expected_output"`
			Facts          json.RawMessage `json:"facts"`
		}
		if json.Unmarshal(raw, &task) != nil {
			continue
		}
		texts = append(texts, task.Context)
		var expected map[string]json.RawMessage
		if json.Unmarshal(task.ExpectedOutput, &expected) == nil {
			for _, name := range strings_(expected["tests"]) {
				add(name, "expected_output")
			}
			var modularity bool
			if json.Unmarshal(expected["modularity_tests"], &modularity) == nil && modularity {
				add("ModularityTests", "modularity_tests")
			}
		}
		var facts map[string]json.RawMessage
		if json.Unmarshal(task.Facts, &facts) == nil {
			for _, name := range strings_(facts["tests_reaching"]) {
				add(name, "tests_reaching")
			}
		}
	}
	for _, text := range texts {
		for _, sentence := range sentences(text) {
			if testWord.MatchString(sentence) {
				plan.Reasons = append(plan.Reasons, sentence)
			}
		}
	}
	return plan
}

var testWord = regexp.MustCompile(`(?i)\btests?\b|Tests?\b`)

// strings_ decodes a JSON array and keeps its strings; anything else in it,
// or a value that is no array, gives nothing.
func strings_(raw json.RawMessage) []string {
	var values []any
	if json.Unmarshal(raw, &values) != nil {
		return nil
	}
	var out []string
	for _, v := range values {
		if s, ok := v.(string); ok {
			out = append(out, s)
		}
	}
	return out
}

func sentences(text string) []string {
	var out []string
	for _, s := range regexp.MustCompile(`(?:[.!?])\s+`).Split(text, -1) {
		if s = strings.TrimSpace(s); s != "" {
			out = append(out, s)
		}
	}
	return out
}

// simpleName is the class of a test name as a plan writes it: a simple or
// fully qualified name, a path, perhaps with "#method" or ".method".
func simpleName(name string) string {
	name = strings.TrimSpace(name)
	name, _, _ = strings.Cut(name, "#")
	name, _, _ = strings.Cut(name, "(")
	name = strings.TrimSuffix(name, ".java")
	name = strings.ReplaceAll(name, "/", ".")
	parts := strings.Split(name, ".")
	for i := len(parts) - 1; i >= 0; i-- {
		if p := parts[i]; p != "" && p[0] >= 'A' && p[0] <= 'Z' {
			return p
		}
	}
	return ""
}

func contains(list []string, s string) bool {
	for _, x := range list {
		if x == s {
			return true
		}
	}
	return false
}
