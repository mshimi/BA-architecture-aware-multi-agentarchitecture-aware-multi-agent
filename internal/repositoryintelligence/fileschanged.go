package repositoryintelligence

// FilesChanged marks the knowledge as stale: the next Synchronize analyzes
// the project again. Ready knowledge is reported as stale from now on; a
// blocked or unsupported project keeps its state, so that its message
// stays visible.
func (e *engine) FilesChanged() {
	e.mutex.Lock()
	defer e.mutex.Unlock()
	e.stale = true
	if e.state == StateReady {
		e.state = StateStale
	}
}
