package repositoryintelligence

import (
	"context"
	"time"
)

// Synchronize analyzes the project again when files changed since the last
// analysis (FilesChanged), and does nothing otherwise. The whole project is
// analyzed, not only the changed files (about a second for a large one);
// questions wait meanwhile.
func (e *engine) Synchronize(ctx context.Context) (SyncResult, error) {
	e.mutex.Lock()
	defer e.mutex.Unlock()
	if !e.stale {
		if e.knowledge == nil {
			return SyncResult{}, ErrNotInitialized
		}
		return SyncResult{SnapshotID: e.snapshotID}, nil
	}
	start := time.Now()
	if _, err := e.analyze(ctx); err != nil {
		return SyncResult{}, err
	}
	return SyncResult{SnapshotID: e.snapshotID, Reanalyzed: true, Duration: time.Since(start)}, nil
}
