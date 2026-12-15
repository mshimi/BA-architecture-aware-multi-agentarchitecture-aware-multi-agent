package evaluation

// The labels that say why a run is not solved.
const (
	LabelDidNotFinish  = "did not finish"
	LabelBuildRed      = "build red"
	LabelCycleRemains  = "cycle remains"
	LabelWorkaround    = "workaround"
	LabelBehaviourLost = "behaviour lost"
	LabelCollateral    = "collateral"
	LabelSuiteRed      = "suite red"
)

// labelOf is the label a lost property gets.
var labelOf = map[string]string{
	"P1": LabelCycleRemains,
	"P3": LabelWorkaround,
	"P4": LabelBehaviourLost,
	"P5": LabelBehaviourLost,
	"P6": LabelCollateral,
}

// Verdict decides whether a run solved its task, by the success table of
// the Z design (§9), in this order: the evaluation did not run through →
// not decidable (nil); the team did not finish, or left the build red →
// false; a property lost or the project's own suite red → false, with the
// labels; something unknown → not decidable; otherwise true. done is the
// team's status. A run outside a benchmark with properties is solved when
// it finished and Passed.
func Verdict(quality Quality, done bool) (solved *bool, labels []string) {
	if quality.Properties == nil {
		result := done && quality.Passed()
		if !done {
			labels = append(labels, LabelDidNotFinish)
		}
		return &result, labels
	}
	if quality.Undecidable != "" {
		return nil, nil
	}
	if !done {
		return boolean(false), []string{LabelDidNotFinish}
	}
	if !quality.BuildOK {
		return boolean(false), []string{LabelBuildRed}
	}
	unknown := quality.SuiteUnknown > 0
	for _, property := range []string{"P1", "P3", "P4", "P5", "P6"} {
		switch quality.Properties[property] {
		case VerdictLost:
			labels = appendOnce(labels, labelOf[property])
		case VerdictUnknown:
			unknown = true
		}
	}
	if quality.SuiteLost > 0 {
		labels = appendOnce(labels, LabelSuiteRed)
	}
	if len(labels) > 0 {
		return boolean(false), labels
	}
	if unknown {
		return nil, nil
	}
	return boolean(true), nil
}

func boolean(value bool) *bool { return &value }

func appendOnce(labels []string, label string) []string {
	for _, existing := range labels {
		if existing == label {
			return labels
		}
	}
	return append(labels, label)
}
