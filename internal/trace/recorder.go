package trace

import (
	"encoding/json"
	"os"
	"path/filepath"
	"sync"
	"time"
)

// FileName is the trace in a trace folder.
const FileName = "trace.jsonl"

// Recorder writes the events of one run into a folder. Its methods may be
// called from several goroutines at once: tasks can run in parallel.
type Recorder struct {
	folder string

	mutex     sync.Mutex
	seq       int
	exchanges int   // raw exchanges written, for their file names
	err       error // the first error, see Err
}

// New creates the folder and an empty trace in it.
func New(folder string) (*Recorder, error) {
	if err := os.MkdirAll(folder, 0o755); err != nil {
		return nil, err
	}
	if err := os.WriteFile(filepath.Join(folder, FileName), nil, 0o644); err != nil {
		return nil, err
	}
	return &Recorder{folder: folder}, nil
}

// Folder is where the trace is written.
func (r *Recorder) Folder() string {
	return r.folder
}

// Record appends an event to the trace. It numbers the event and sets its
// time when it has none. A run must not stop because its trace cannot be
// written, so an error is kept for Err instead of being returned.
func (r *Recorder) Record(event Event) {
	r.mutex.Lock()
	defer r.mutex.Unlock()
	r.record(event)
}

// record appends an event; the mutex is held.
func (r *Recorder) record(event Event) {
	r.seq++
	event.Seq = r.seq
	if event.Time.IsZero() {
		event.Time = time.Now()
	}
	line, err := json.Marshal(event)
	if err == nil {
		err = appendLine(filepath.Join(r.folder, FileName), line)
	}
	r.keep(err)
}

// keep remembers the first error; the mutex is held.
func (r *Recorder) keep(err error) {
	if err != nil && r.err == nil {
		r.err = err
	}
}

// Err is the first error while writing the trace, or nil.
func (r *Recorder) Err() error {
	r.mutex.Lock()
	defer r.mutex.Unlock()
	return r.err
}

func appendLine(path string, line []byte) error {
	file, err := os.OpenFile(path, os.O_APPEND|os.O_WRONLY|os.O_CREATE, 0o644)
	if err != nil {
		return err
	}
	if _, err := file.Write(append(line, '\n')); err != nil {
		file.Close()
		return err
	}
	return file.Close()
}
