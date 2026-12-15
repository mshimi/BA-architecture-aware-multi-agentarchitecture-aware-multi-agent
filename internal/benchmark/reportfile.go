package benchmark

import (
	"bufio"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
)

// ReportFile is where the hidden tests and the diagnostic write their
// lines, relative to the project: one JSON object per line.
const ReportFile = "target/benchmark-report.jsonl"

// ReportLine is one line of the report file: the stage a behaviour test
// method reached (kind "stage"), or an observation a test reports without
// judging it (kind "report", e.g. R1 the dependency direction, R2 the
// isolation diagnostic).
//
//	{"kind":"stage","class":"BenchmarkZ1ABehaviorTests","method":"p4_figuresReachTheCard","stage":"operation attempted"}
//	{"kind":"report","class":"BenchmarkZ1AModulithTests","name":"R1","data":{"direction":"original"}}
type ReportLine struct {
	Kind   string          `json:"kind"`
	Class  string          `json:"class"`
	Method string          `json:"method,omitempty"`
	Stage  string          `json:"stage,omitempty"`
	Name   string          `json:"name,omitempty"`
	Data   json.RawMessage `json:"data,omitempty"`
}

// ReadReport reads the report file of a project; a project without one
// gives no lines and no error. A line that is not a report line is an
// error that names its number.
func ReadReport(root string) ([]ReportLine, error) {
	file, err := os.Open(filepath.Join(root, filepath.FromSlash(ReportFile)))
	if errors.Is(err, os.ErrNotExist) {
		return nil, nil
	}
	if err != nil {
		return nil, err
	}
	defer file.Close()

	var lines []ReportLine
	scanner := bufio.NewScanner(file)
	scanner.Buffer(make([]byte, 1<<20), 1<<20)
	for number := 1; scanner.Scan(); number++ {
		if len(scanner.Bytes()) == 0 {
			continue
		}
		var line ReportLine
		if err := json.Unmarshal(scanner.Bytes(), &line); err != nil || line.Kind == "" {
			return lines, fmt.Errorf("%s line %d is not a report line", ReportFile, number)
		}
		lines = append(lines, line)
	}
	return lines, scanner.Err()
}

// RemoveReport deletes the report file, so that a test run starts with an
// empty one.
func RemoveReport(root string) error {
	err := os.Remove(filepath.Join(root, filepath.FromSlash(ReportFile)))
	if errors.Is(err, os.ErrNotExist) {
		return nil
	}
	return err
}
