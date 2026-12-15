package repositoryintelligence

import (
	"context"
)

// Status reports the current state of the stored knowledge.
func (e *engine) Status(ctx context.Context) (Status, error) {
	e.mutex.RLock()
	defer e.mutex.RUnlock()
	return Status{
		State:      e.state,
		SnapshotID: e.snapshotID,
		Message:    e.message,
	}, nil
}
