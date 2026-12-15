package main

import (
	"encoding/json"
	"os"
	"os/exec"
	"path/filepath"
	"testing"

	"multi_agent/internal/llm"
)

func call(id, name, arguments string) llm.ToolCall {
	return llm.ToolCall{ID: id, Name: name, Arguments: json.RawMessage(arguments)}
}

func conversation() []llm.Message {
	first := "Task: User task: fix it.\n\nWorker roles you can give tasks to:\n- tester: runs ModularityTests.\n\n" +
		"Facts about the repository prepared for this task:\nTypes:\n- com.example.MediaHandler\n\nBudget: 25 calls."
	return []llm.Message{
		{Role: llm.RoleUser, Text: first},
		{Role: llm.RoleAssistant, ToolCalls: []llm.ToolCall{call("1", "search_code", `{"query":"import com.example.media"}`)}},
		{Role: llm.RoleUser, ToolResults: []llm.ToolResult{{CallID: "1", Content: "src/test/java/com/example/media/MediaControllerTest.java:3: import ..."}}},
		{Role: llm.RoleAssistant, ToolCalls: []llm.ToolCall{call("2", "finish", `{"tasks":[{"expected_output":{"tests":["RefusedOnlyTest"]}}]}`)}},
		{Role: llm.RoleUser, ToolResults: []llm.ToolResult{{CallID: "2", Content: "you planned no tester task", IsError: true}}},
		{Role: llm.RoleAssistant, ToolCalls: []llm.ToolCall{call("3", "finish",
			`{"interpretation":"Run the media tests. Nothing else.","tasks":["a string, not a task",`+
				`{"context":"The controller test starts Spring.","expected_output":{"tests":["com.example.media.MediaControllerTest","OwnIdeaTest#run"],"modularity_tests":true},`+
				`"facts":{"tests_reaching":["com.example.media.MediaHandlerTest"]}}]}`)}},
		{Role: llm.RoleUser, ToolResults: []llm.ToolResult{{CallID: "3", Content: "result accepted"}}},
	}
}

func TestAcceptedFinishSkipsTheRefusedOne(t *testing.T) {
	c, index, ok := acceptedFinish(conversation())
	if !ok || c.ID != "3" || index != 5 {
		t.Fatalf("got call %q at %d, ok %v; want call 3 at 5", c.ID, index, ok)
	}
}

func TestReadPlanIsLenientAndCollectsEveryPlace(t *testing.T) {
	c, _, _ := acceptedFinish(conversation())
	plan := readPlan(c.Arguments)
	got := map[string][]string{}
	for _, test := range plan.Tests {
		got[test.Simple] = test.Places
	}
	want := map[string]string{
		"MediaControllerTest": "expected_output",
		"OwnIdeaTest":         "expected_output",
		"ModularityTests":     "modularity_tests",
		"MediaHandlerTest":    "tests_reaching",
	}
	if len(got) != len(want) {
		t.Fatalf("tests %v, want %v", got, want)
	}
	for name, place := range want {
		if len(got[name]) != 1 || got[name][0] != place {
			t.Errorf("%s: places %v, want [%s]", name, got[name], place)
		}
	}
	if len(plan.Reasons) != 2 {
		t.Errorf("reasons %q, want the two sentences about tests", plan.Reasons)
	}
}

func TestFirstSource(t *testing.T) {
	messages := conversation()
	_, index, _ := acceptedFinish(messages)
	segs := segments(messages, index)
	cases := map[string]string{
		"ModularityTests":     sourceRoleText,
		"MediaControllerTest": "search_code",
		"OwnIdeaTest":         sourceNone,
		"RefusedOnlyTest":     sourceNone, // only in a refused plan, the model's own
		"MediaHandler":        sourceRIContext,
	}
	for simple, want := range cases {
		if got := firstSource(simple, segs, nil); got.Kind != want {
			t.Errorf("%s: source %q, want %q", simple, got.Kind, want)
		}
	}
	if got := firstSource("MediaHandlerTest", segs, map[string]bool{"MediaHandlerTest": true}); got.Kind != sourceEarlierPlan {
		t.Errorf("MediaHandlerTest: source %q, want %q", got.Kind, sourceEarlierPlan)
	}
	if got := firstSource("MediaControllerTest", segs, nil); got.Call != `{"query":"import com.example.media"}` {
		t.Errorf("call %q", got.Call)
	}
}

func TestSimpleName(t *testing.T) {
	for name, want := range map[string]string{
		"com.example.demo.media.MediaControllerTest":          "MediaControllerTest",
		"MediaControllerTest#uploads":                         "MediaControllerTest",
		"com.example.demo.media.MediaControllerTest.uploads":  "MediaControllerTest",
		"src/test/java/com/example/demo/ModularityTests.java": "ModularityTests",
		"the whole suite": "",
	} {
		if got := simpleName(name); got != want {
			t.Errorf("simpleName(%q) = %q, want %q", name, got, want)
		}
	}
}

func TestClassifier(t *testing.T) {
	if _, err := exec.LookPath("git"); err != nil {
		t.Skip("git is not installed")
	}
	repo := t.TempDir()
	write := func(name, text string) {
		path := filepath.Join(repo, "src/test/java/x", name)
		os.MkdirAll(filepath.Dir(path), 0o755)
		if err := os.WriteFile(path, []byte(text), 0o644); err != nil {
			t.Fatal(err)
		}
	}
	write("AppTest.java", "package x;\n@SpringBootTest\nclass AppTest {}\n")
	write("ModuleTest.java", "package x;\n@ApplicationModuleTest\nclass ModuleTest {}\n")
	write("WebTest.java", "package x;\n@WebMvcTest\nclass WebTest {}\n")
	write("ChildTest.java", "package x;\nclass ChildTest extends AppTest {}\n")
	write("ModularityTests.java", "package x;\nclass ModularityTests {}\n")
	gitRun := func(args ...string) {
		cmd := exec.Command("git", append([]string{"-C", repo, "-c", "user.name=t", "-c", "user.email=t@t"}, args...)...)
		if out, err := cmd.CombinedOutput(); err != nil {
			t.Fatalf("git %v: %v\n%s", args, err, out)
		}
	}
	gitRun("init", "-q")
	gitRun("add", ".")
	gitRun("commit", "-q", "-m", "tests")
	c, err := newClassifier(repo, "HEAD")
	if err != nil {
		t.Fatal(err)
	}
	for simple, want := range map[string]string{
		"AppTest": kindApp, "ModuleTest": kindApp, "WebTest": kindSlice, "ChildTest": kindApp,
		"ModularityTests": kindPlain, "MissingTest": kindUnknown,
	} {
		if got := c.kind(simple); got != want {
			t.Errorf("%s: kind %q, want %q", simple, got, want)
		}
	}
}

func TestReadOverrides(t *testing.T) {
	path := filepath.Join(t.TempDir(), "re.txt")
	os.WriteFile(path, []byte("v2.5-N3-N3-ticket-baseline-1 | Tests run: 8, Errors: 1 | failed: A B \n"+
		"v2.5-N3-N3-ticket-ri_manager-2 | Tests run: 8 | failed: none\n"), 0o644)
	got, err := readOverrides(path)
	if err != nil {
		t.Fatal(err)
	}
	if got["v2.5-N3-N3-ticket-baseline-1"] || !got["v2.5-N3-N3-ticket-ri_manager-2"] || len(got) != 2 {
		t.Errorf("overrides %v", got)
	}
}
