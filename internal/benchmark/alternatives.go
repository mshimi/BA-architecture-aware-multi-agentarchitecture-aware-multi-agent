package benchmark

import (
	"path/filepath"
	"sort"
)

// Alternatives lists the patches of the task's other correct repairs,
// sorted; none when the task has no such folder.
func Alternatives(task Task) ([]string, error) {
	if task.Alternatives == "" {
		return nil, nil
	}
	patches, err := filepath.Glob(filepath.Join(task.Folder, task.Alternatives, "*.patch"))
	sort.Strings(patches)
	return patches, err
}

// DiagnosticPatches lists the patches the diagnostic is run on, sorted.
func DiagnosticPatches(task Task) ([]string, error) {
	if task.DiagnosticPatches == "" {
		return nil, nil
	}
	patches, err := filepath.Glob(filepath.Join(task.Folder, task.DiagnosticPatches, "*.patch"))
	sort.Strings(patches)
	return patches, err
}
