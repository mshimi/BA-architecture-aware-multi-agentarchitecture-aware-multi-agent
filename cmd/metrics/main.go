// metrics compares the conditions of the experiment from the telemetry
// that agentic-se writes, as a Markdown table: tokens, search and read
// calls and runtime per successfully completed task, and more per task.
//
//	metrics -telemetry runs/telemetry.jsonl
//	metrics -telemetry runs/telemetry.jsonl -out results.md
//
// The records must come from one program with one setting (harness
// version, prompt, config and task set hash, model, effort); otherwise
// metrics says which records differ and stops. -mixed skips that check,
// e.g. to look at old pilot data.
package main

import (
	"flag"
	"fmt"
	"os"

	"multi_agent/internal/telemetry"
)

func main() {
	path := flag.String("telemetry", "runs/telemetry.jsonl", "the telemetry file agentic-se writes")
	out := flag.String("out", "", "write the Markdown into this file instead of printing it")
	mixed := flag.Bool("mixed", false, "allow records of different programs or settings (not a series)")
	flag.Parse()

	records, err := telemetry.ReadJSONLines(*path)
	if err != nil {
		fmt.Fprintln(os.Stderr, "metrics:", err)
		os.Exit(1)
	}
	if len(records) == 0 {
		fmt.Fprintln(os.Stderr, "metrics: no tasks in", *path)
		os.Exit(1)
	}
	if err := telemetry.CheckSeries(records); err != nil && !*mixed {
		fmt.Fprintln(os.Stderr, "metrics: not one series:", err, "(use -mixed to compare anyway)")
		os.Exit(1)
	}
	text := "# Experiment: " + fmt.Sprint(len(records)) + " tasks\n\n" + telemetry.Markdown(telemetry.Summarize(records), records) +
		"\n## Architecture checks\n\n" + telemetry.ArchitectureTable(records) +
		"\n## Cost per role, successful runs\n\n" + telemetry.RoleMarkdown(telemetry.SummarizeRoles(records, true)) +
		"\n## Cost per role, all runs\n\n" + telemetry.RoleMarkdown(telemetry.SummarizeRoles(records, false))
	if *out == "" {
		fmt.Print(text)
		return
	}
	if err := os.WriteFile(*out, []byte(text), 0o644); err != nil {
		fmt.Fprintln(os.Stderr, "metrics:", err)
		os.Exit(1)
	}
}
