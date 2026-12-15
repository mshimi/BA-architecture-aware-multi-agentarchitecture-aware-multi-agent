package benchmark

// The stages a behaviour test method writes into the report file, each
// before the thing it names happens, so that a crash inside it still
// leaves the stage.
const (
	StageFixture   = "fixture established" // both cards answered 200 at baseline
	StageOperation = "operation attempted" // the operation under test is about to be invoked
	StageProperty  = "property checked"    // the assertion on the response and the awaited card is about to run
)

// StageRank orders the stages: 0 for none, then fixture, operation,
// property.
func StageRank(stage string) int {
	switch stage {
	case StageFixture:
		return 1
	case StageOperation:
		return 2
	case StageProperty:
		return 3
	}
	return 0
}

// LastStage is the furthest stage a test method wrote, or "" when it wrote
// none. class is the simple class name.
func LastStage(lines []ReportLine, class, method string) string {
	last := ""
	for _, line := range lines {
		if line.Kind == "stage" && line.Class == class && line.Method == method && StageRank(line.Stage) > StageRank(last) {
			last = line.Stage
		}
	}
	return last
}
