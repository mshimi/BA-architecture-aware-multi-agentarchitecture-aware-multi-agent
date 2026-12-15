// trace writes trace.md for a saved run: the whole run as a readable story,
// from the trace.jsonl that agentic-se writes into the run's folder; and
// architecture.md, the audit trail of the architecture checks.
//
//	trace <run folder>          e.g. trace runs/task-20261009-120301
//
// agentic-se writes trace.md itself at the end of a run; this command is for
// a run that stopped before, or after changing how trace.md looks.
package main

import (
	"fmt"
	"os"
	"path/filepath"

	"multi_agent/internal/trace"
)

func main() {
	if len(os.Args) != 2 {
		fmt.Fprintln(os.Stderr, "usage: trace <run folder>")
		os.Exit(2)
	}
	folder := os.Args[1]
	events, err := trace.Read(folder)
	if err != nil {
		fmt.Fprintln(os.Stderr, "trace:", err)
		os.Exit(1)
	}
	path := filepath.Join(folder, "trace.md")
	if err := os.WriteFile(path, []byte(trace.Markdown(events)), 0o644); err != nil {
		fmt.Fprintln(os.Stderr, "trace:", err)
		os.Exit(1)
	}
	architecture := filepath.Join(folder, trace.ArchitectureFileName)
	if err := os.WriteFile(architecture, []byte(trace.ArchitectureMarkdown(events)), 0o644); err != nil {
		fmt.Fprintln(os.Stderr, "trace:", err)
		os.Exit(1)
	}
	fmt.Printf("%s: %d events; %s\n", path, len(events), architecture)
}
