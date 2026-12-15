package main

import (
	"os"

	"multi_agent/internal/benchmark"
)

// localRepository returns the project's repository from project.json when
// it is a folder on this machine, e.g. the snapshot test-projects/notjusttours
// (relative to the folder the command runs in, the repository's root). It
// returns "" for a URL or a folder that is not there, so the command still
// asks for -source.
func localRepository(project benchmark.Project) string {
	info, err := os.Stat(project.Repository)
	if err != nil || !info.IsDir() {
		return ""
	}
	return project.Repository
}
