package trace

import (
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"strings"
)

// Read reads the events of the trace in a folder.
func Read(folder string) ([]Event, error) {
	content, err := os.ReadFile(filepath.Join(folder, FileName))
	if err != nil {
		return nil, err
	}
	var events []Event
	for number, line := range strings.Split(string(content), "\n") {
		if strings.TrimSpace(line) == "" {
			continue
		}
		var event Event
		if err := json.Unmarshal([]byte(line), &event); err != nil {
			return events, fmt.Errorf("%s line %d: %w", FileName, number+1, err)
		}
		events = append(events, event)
	}
	return events, nil
}
