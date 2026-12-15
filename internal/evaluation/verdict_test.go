package evaluation

import (
	"slices"
	"testing"
)

var applicable = []string{"P1", "P3", "P4", "P5", "P6"}

func TestPropertiesWorstWins(t *testing.T) {
	verdicts := []MethodVerdict{
		{Property: "P1", Verdict: VerdictPass},
		{Property: "P3", Verdict: VerdictPass},
		{Property: "P4", Verdict: VerdictPass},
		{Property: "P4", Verdict: VerdictLost},
		{Property: "P5", Verdict: VerdictTimeout},
		{Property: "", Verdict: VerdictLost}, // a method that is no property
	}
	got := properties(verdicts, applicable)
	want := map[string]string{"P1": "pass", "P2": "n/a", "P3": "pass", "P4": "lost", "P5": "unknown", "P6": "unknown"}
	for property, verdict := range want {
		if got[property] != verdict {
			t.Errorf("%s: %q, want %q", property, got[property], verdict)
		}
	}
	if got := properties(nil, []string{"P1"}); got["P1"] != "unknown" || got["P5"] != "n/a" {
		t.Errorf("no method ran: %v", got)
	}
}

func pass(properties ...string) map[string]string {
	result := map[string]string{"P1": "n/a", "P2": "n/a", "P3": "n/a", "P4": "n/a", "P5": "n/a", "P6": "n/a"}
	for _, property := range properties {
		result[property] = VerdictPass
	}
	return result
}

// TestVerdictFollowsTheSuccessTable: one case per row of the design's table
// (§9), and the precedence between them.
func TestVerdictFollowsTheSuccessTable(t *testing.T) {
	good := Quality{BuildOK: true, Properties: pass(applicable...)}
	lost := Quality{BuildOK: true, Properties: pass(applicable...)}
	lost.Properties["P1"], lost.Properties["P4"] = VerdictLost, VerdictLost
	unknown := Quality{BuildOK: true, Properties: pass(applicable...)}
	unknown.Properties["P5"] = VerdictUnknown
	lostAndUnknown := Quality{BuildOK: true, Properties: pass(applicable...), SuiteUnknown: 1}
	lostAndUnknown.Properties["P3"] = VerdictLost
	suiteRed := Quality{BuildOK: true, Properties: pass(applicable...), SuiteLost: 2}
	undecidable := Quality{BuildOK: true, Properties: pass(applicable...), Undecidable: "the suite did not run"}
	undecidable.Properties["P1"] = VerdictLost
	buildRed := Quality{BuildOK: false, Properties: pass(applicable...)}

	cases := []struct {
		name   string
		q      Quality
		done   bool
		solved string // "true", "false", "nil"
		labels []string
	}{
		{"row 1: undecidable beats a lost property", undecidable, true, "nil", nil},
		{"row 2: not done", good, false, "false", []string{LabelDidNotFinish}},
		{"build red at the end", buildRed, true, "false", []string{LabelBuildRed}},
		{"row 3: lost, with labels", lost, true, "false", []string{LabelCycleRemains, LabelBehaviourLost}},
		{"row 3 beats row 4: a lost property with something unknown", lostAndUnknown, true, "false", []string{LabelWorkaround}},
		{"row 3: the suite", suiteRed, true, "false", []string{LabelSuiteRed}},
		{"row 4: unknown", unknown, true, "nil", nil},
		{"row 5: solved", good, true, "true", nil},
	}
	for _, c := range cases {
		solved, labels := Verdict(c.q, c.done)
		got := "nil"
		if solved != nil {
			got = map[bool]string{true: "true", false: "false"}[*solved]
		}
		if got != c.solved || !slices.Equal(labels, c.labels) {
			t.Errorf("%s: solved %s, labels %v; want %s, %v", c.name, got, labels, c.solved, c.labels)
		}
	}

	// Outside a benchmark with properties the old rule decides.
	plain := Quality{BuildOK: true, HiddenTests: []string{"BenchmarkN1Tests"}, HiddenTestsRun: 3}
	if solved, _ := Verdict(plain, true); solved == nil || !*solved {
		t.Error("a passed run without properties is solved")
	}
	if solved, labels := Verdict(plain, false); solved == nil || *solved || !slices.Equal(labels, []string{LabelDidNotFinish}) {
		t.Errorf("not done: %v %v", solved, labels)
	}
}

func TestConfigurationTouched(t *testing.T) {
	got := configurationTouched([]string{"src/main/java/A.java", "src/main/resources/application.properties", "pom.xml", "src/test/resources/x.properties"})
	if !slices.Equal(got, []string{"src/main/resources/application.properties", "pom.xml"}) {
		t.Errorf("got %v", got)
	}
}
