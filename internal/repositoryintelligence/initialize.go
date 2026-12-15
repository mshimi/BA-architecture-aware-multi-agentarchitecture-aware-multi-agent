package repositoryintelligence

import (
	"context"
	"fmt"
	"time"

	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Initialize detects the project's technology, runs the matching analyzer
// and keeps its knowledge. Questions wait until it is done.
func (e *engine) Initialize(ctx context.Context) (InitResult, error) {
	e.mutex.Lock()
	defer e.mutex.Unlock()
	return e.analyze(ctx)
}

// analyze is Initialize under the lock; Synchronize uses it too. A
// successful analysis is fresh: the files that changed before it are in it.
func (e *engine) analyze(ctx context.Context) (InitResult, error) {
	start := time.Now()
	e.state = StateInitializing
	e.message = ""

	analyzer, err := e.chooseAnalyzer(ctx)
	if err != nil {
		e.state = StateUnsupportedProject
		e.message = err.Error()
		return InitResult{}, err
	}

	knowledge, err := analyzer.Analyze(ctx, e.projectPath)
	if err != nil {
		e.state = StateBlockedByBuild
		e.message = err.Error()
		return InitResult{}, fmt.Errorf("analyze project with %s: %w", analyzer.Name(), err)
	}

	e.analyzer = analyzer
	e.knowledge = knowledge
	e.snapshotID = newSnapshotID()
	e.state = StateReady
	e.stale = false

	return InitResult{
		SnapshotID: e.snapshotID,
		Analyzer:   analyzer.Name(),
		Modules:    len(knowledge.Modules()),
		Violations: len(knowledge.Violations()),
		Warnings:   knowledge.Warnings(),
		Duration:   time.Since(start),
	}, nil
}

// chooseAnalyzer returns the first analyzer that supports the project.
func (e *engine) chooseAnalyzer(ctx context.Context) (model.Analyzer, error) {
	for _, analyzer := range e.analyzers {
		supported, err := analyzer.Supports(ctx, e.projectPath)
		if err != nil {
			return nil, fmt.Errorf("check project with %s: %w", analyzer.Name(), err)
		}
		if supported {
			return analyzer, nil
		}
	}
	return nil, ErrUnsupportedProject
}

// newSnapshotID identifies one analyzed state of the repository.
// For now it is just the time of the analysis. Later it will be derived
// from the repository state (git commit or file hashes).
func newSnapshotID() string {
	return time.Now().UTC().Format("20060102-150405.000")
}
