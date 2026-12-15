package main

import (
	"path/filepath"
	"testing"
)

// TestPromptsFileIsCurrent fails when a prompt changed in the code and
// PROMPTS.md was not generated again: a change to a prompt is a change to
// the program, and the file is its record.
func TestPromptsFileIsCurrent(t *testing.T) {
	_, generated, err := split(filepath.Join("..", "..", "PROMPTS.md"))
	if err != nil {
		t.Fatal(err)
	}
	if generated != generate() {
		t.Error("PROMPTS.md is out of date; run go run ./cmd/prompts -write")
	}
}
