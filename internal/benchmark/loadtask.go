package benchmark

import "path/filepath"

// LoadTask reads one task from its folder (the folder with task.json).
func LoadTask(folder string) (Task, error) {
	var task Task
	if err := readJSON(filepath.Join(folder, "task.json"), &task); err != nil {
		return Task{}, err
	}
	task.Folder = folder
	return task, nil
}
