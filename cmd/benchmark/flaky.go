package main

import (
	"context"
	"encoding/json"
	"fmt"
	"sort"
	"strings"
	"time"

	"multi_agent/internal/benchmark"
	"multi_agent/internal/tools"
	"multi_agent/internal/tools/testing"
)

// flakyRuns is how often the whole suite with the hidden tests runs on the
// original program to find the methods that fail on their own.
const flakyRuns = 3

// flaky runs the project's suite with the task's hidden tests three times
// on the original program and prints the methods that failed or ended with
// an error in any run, as the JSON array for task.json's "flaky". Three
// green runs do not prove a method stable; the list names the known
// unstable ones, and the evaluation's timeout route handles the rest.
func flaky(ctx context.Context, project benchmark.Project, task benchmark.Task, source, dest string) error {
	if err := benchmark.PrepareBase(ctx, project, source, dest); err != nil {
		return err
	}
	workspace, err := tools.NewWorkspace(dest)
	if err != nil {
		return err
	}
	if _, err := benchmark.CopyHiddenTests(task, dest); err != nil {
		return err
	}
	unstable := map[string]bool{}
	for i := 0; i < flakyRuns; i++ {
		result := testing.Run(ctx, workspace, nil, 30*time.Minute)
		if result.Problem != "" {
			return fmt.Errorf("run %d did not finish: %s", i+1, result.Problem)
		}
		for _, method := range result.Methods {
			if method.Status == "failed" || method.Status == "error" {
				unstable[simpleClass(method.Class)+"#"+method.Method] = true
			}
		}
		fmt.Printf("run %d: %s\n", i+1, summary(result))
	}
	var list []string
	for name := range unstable {
		list = append(list, name)
	}
	sort.Strings(list)
	encoded, _ := json.Marshal(list)
	fmt.Printf("\"flaky\": %s\n", encoded)
	return nil
}

func simpleClass(class string) string {
	return class[strings.LastIndex(class, ".")+1:]
}
