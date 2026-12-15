package tools

import (
	"fmt"
	"strings"
)

// Side says which end of a result is kept when it is cut.
type Side int

const (
	KeepHead Side = iota // lists, files: the start says what follows
	KeepTail             // build and test output: the end has the summary
)

// Limit bounds the result of one tool call (the execution engine's
// "constraint-based filtering", book ch. 7). MaxBytes 0 means the tool
// bounds its own result (ri_*, run_tests, build_validate) and the catalog
// does not cut it.
type Limit struct {
	MaxBytes int
	Keep     Side
	Notice   string // what to do instead, e.g. "narrow the query, path or file_pattern"
}

// DefaultLimit is the limit of a tool that names none.
var DefaultLimit = Limit{MaxBytes: 20 * 1024, Keep: KeepHead, Notice: "narrow the call to see the rest"}

// StepMaxBytes bounds all tool results of one model step together; the
// agent loop withholds what does not fit.
const StepMaxBytes = 48 * 1024

// Limited is a tool with its own limit.
type Limited interface {
	Limit() Limit
}

// limitOf is a tool's limit, or DefaultLimit.
func limitOf(tool Tool) Limit {
	if limited, ok := tool.(Limited); ok {
		return limited.Limit()
	}
	return DefaultLimit
}

// applyLimit cuts a result that is larger than its limit, at a line
// boundary, and says so at the cut.
func applyLimit(result Result, limit Limit) Result {
	if limit.MaxBytes <= 0 || len(result.Content) <= limit.MaxBytes {
		return result
	}
	kept, leftOut := cut(result.Content, limit)
	if leftOut == 0 {
		return result
	}
	kb := (leftOut + 1023) / 1024
	if limit.Keep == KeepTail {
		result.Content = fmt.Sprintf("[the first %d KB of the output were left out]\n", kb) + kept
	} else {
		notice := fmt.Sprintf("[cut: %d KB more were left out", kb)
		if limit.Notice != "" {
			notice += " — " + limit.Notice
		}
		result.Content = strings.TrimSuffix(kept, "\n") + "\n" + notice + "]\n"
	}
	result.Truncated = true
	return result
}

// cut keeps the head or the tail of a text, at most limit.MaxBytes, and
// never cuts inside a line: the head ends after the last line break that
// fits, the tail starts after the first line break of the part to drop.
// A text whose first (or last) line alone is too long is kept whole; the
// tools shorten long lines themselves. leftOut is how many bytes went.
func cut(text string, limit Limit) (kept string, leftOut int) {
	if len(text) <= limit.MaxBytes {
		return text, 0
	}
	if limit.Keep == KeepTail {
		start := len(text) - limit.MaxBytes
		next := strings.IndexByte(text[start:], '\n')
		if next < 0 {
			return text, 0
		}
		start += next + 1
		return text[start:], start
	}
	end := strings.LastIndexByte(text[:limit.MaxBytes], '\n')
	if end < 0 {
		return text, 0
	}
	return text[:end+1], len(text) - end - 1
}

// CutLines keeps the head or the tail of a text at line boundaries, at most
// maxBytes, for tools that bound their own output. leftOut is how many
// bytes went.
func CutLines(text string, maxBytes int, keep Side) (kept string, leftOut int) {
	return cut(text, Limit{MaxBytes: maxBytes, Keep: keep})
}
