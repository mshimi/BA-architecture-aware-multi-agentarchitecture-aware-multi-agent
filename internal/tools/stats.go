package tools

import (
	"sort"
	"sync"
)

// Stats counts the tool calls of one run. The experiment compares how
// much the agents search and read with and without prepared context, so
// every call goes through here (see Catalog.Call).
type Stats struct {
	mutex        sync.Mutex
	calls        map[string]int
	byCapability map[Capability]int
	errors       map[string]int
	characters   int
	filesRead    map[string]int // path -> how often it was read
	reads        int
	lines        int
	written      map[string]int // path -> how often it was changed
	added        int
	removed      int
	truncated    map[string]int // tool -> results cut at the tool's limit
	withheld     map[string]int // tool -> results withheld because the step was full
}

// NewStats creates empty counts.
func NewStats() *Stats {
	return &Stats{calls: map[string]int{}, byCapability: map[Capability]int{}, errors: map[string]int{}, filesRead: map[string]int{},
		written: map[string]int{}, truncated: map[string]int{}, withheld: map[string]int{}}
}

// Record counts one call and what it returned. capability is the tool's;
// a call of an unknown tool has none.
func (s *Stats) Record(tool string, capability Capability, result Result) {
	s.mutex.Lock()
	defer s.mutex.Unlock()
	s.calls[tool]++
	if capability != "" {
		s.byCapability[capability]++
	}
	if result.IsError {
		s.errors[tool]++
	}
	if result.Truncated {
		s.truncated[tool]++
	}
	s.characters += len(result.Content)
	for _, read := range result.Reads {
		s.filesRead[read.Path]++
		s.reads++
		s.lines += read.Lines
	}
	for _, write := range result.Writes {
		s.written[write.Path]++
		s.added += write.Added
		s.removed += write.Removed
	}
}

// RecordWithheld counts a result the agent loop withheld because the
// step's results were full (StepMaxBytes).
func (s *Stats) RecordWithheld(tool string) {
	s.mutex.Lock()
	defer s.mutex.Unlock()
	s.withheld[tool]++
}

// Snapshot is a copy of the counts at one moment.
type Snapshot struct {
	Calls          map[string]int     // tool -> calls
	ByCapability   map[Capability]int // capability -> calls of its tools
	Errors         map[string]int     // tool -> calls that ended in an error
	TotalCalls     int
	Characters     int // characters returned to the model, all calls
	FileReads      int // file reads, all tools
	UniqueFiles    int // different files read
	DuplicateReads int // reads of a file that had been read before
	LinesRead      int
	Files          []string // the files read, sorted

	FilesWritten []string // the files changed, sorted
	LinesAdded   int
	LinesRemoved int

	Truncated int // results cut at their tool's limit
	Withheld  int // results withheld because the step was full
}

// Snapshot returns the counts so far.
func (s *Stats) Snapshot() Snapshot {
	s.mutex.Lock()
	defer s.mutex.Unlock()
	snapshot := Snapshot{
		Calls:        map[string]int{},
		ByCapability: map[Capability]int{},
		Errors:       map[string]int{},
		Characters:   s.characters,
		FileReads:    s.reads,
		UniqueFiles:  len(s.filesRead),
		LinesRead:    s.lines,
	}
	for tool, n := range s.calls {
		snapshot.Calls[tool] = n
		snapshot.TotalCalls += n
	}
	for capability, n := range s.byCapability {
		snapshot.ByCapability[capability] = n
	}
	for tool, n := range s.errors {
		snapshot.Errors[tool] = n
	}
	for path := range s.filesRead {
		snapshot.Files = append(snapshot.Files, path)
	}
	sort.Strings(snapshot.Files)
	snapshot.DuplicateReads = s.reads - len(s.filesRead)
	for path := range s.written {
		snapshot.FilesWritten = append(snapshot.FilesWritten, path)
	}
	sort.Strings(snapshot.FilesWritten)
	snapshot.LinesAdded = s.added
	snapshot.LinesRemoved = s.removed
	for _, n := range s.truncated {
		snapshot.Truncated += n
	}
	for _, n := range s.withheld {
		snapshot.Withheld += n
	}
	return snapshot
}
