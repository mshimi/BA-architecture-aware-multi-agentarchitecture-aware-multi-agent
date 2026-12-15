package trace

import (
	"fmt"
	"os"
	"path/filepath"
	"strings"

	"multi_agent/internal/llm"
)

// RawFolder holds the raw HTTP exchanges in a trace folder.
const RawFolder = "raw"

// Exchange saves one HTTP exchange with the provider, byte for byte, as
// raw/<number>-<task>-request.json and -response.json, and records an event
// that names the files. Give it to llm.WithExchanges.
func (r *Recorder) Exchange(exchange llm.Exchange) {
	r.mutex.Lock()
	defer r.mutex.Unlock()
	r.exchanges++
	task := exchange.Task
	if task == "" {
		task = "none"
	}
	base := fmt.Sprintf("%04d-%s", r.exchanges, safeName(task))
	files := []string{RawFolder + "/" + base + "-request.json", RawFolder + "/" + base + "-response.json"}
	contents := [][]byte{exchange.Request, exchange.Response}
	r.keep(os.MkdirAll(filepath.Join(r.folder, RawFolder), 0o755))
	for i, file := range files {
		r.keep(os.WriteFile(filepath.Join(r.folder, filepath.FromSlash(file)), contents[i], 0o644))
	}
	r.record(Event{Kind: KindRaw, Time: exchange.Started, Task: exchange.Task, Seconds: exchange.Duration.Seconds(),
		Status: fmt.Sprint(exchange.Status), Reason: exchange.Error, Files: files,
		Data: map[string]any{"provider": exchange.Provider, "url": exchange.URL, "attempt": exchange.Attempt}})
}

// safeName keeps the letters, digits and dashes of a task ID for a file
// name; anything else becomes "_".
func safeName(name string) string {
	var result strings.Builder
	for _, c := range name {
		isLetter := (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
		isDigit := c >= '0' && c <= '9'
		if isLetter || isDigit || c == '-' {
			result.WriteRune(c)
		} else {
			result.WriteRune('_')
		}
	}
	return result.String()
}
