package repositoryintelligence

import (
	"context"
	"errors"
	"sync"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/model"
)

func TestSynchronizeNeedsInitialize(t *testing.T) {
	e := &engine{projectPath: "/project", analyzers: []model.Analyzer{&fakeAnalyzer{name: "java", supports: true}}}
	if _, err := e.Synchronize(context.Background()); !errors.Is(err, ErrNotInitialized) {
		t.Errorf("err = %v, want ErrNotInitialized", err)
	}
}

func TestSynchronizeAnalyzesOnlyAfterFilesChanged(t *testing.T) {
	analyzer := &fakeAnalyzer{name: "java", supports: true, knowledge: fakeKnowledge{modules: []model.Module{fakeModule{name: "order"}}}}
	e := &engine{projectPath: "/project", analyzers: []model.Analyzer{analyzer}}
	ctx := context.Background()
	initialized, err := e.Initialize(ctx)
	if err != nil {
		t.Fatal(err)
	}

	// Nothing changed: the same snapshot, no analysis.
	result, err := e.Synchronize(ctx)
	if err != nil || result.Reanalyzed || result.SnapshotID != initialized.SnapshotID || analyzer.analyses != 1 {
		t.Errorf("unchanged: %+v, %v, analyses %d", result, err, analyzer.analyses)
	}

	// Files changed: the status says stale until the next Synchronize.
	e.FilesChanged()
	if status, _ := e.Status(ctx); status.State != StateStale || status.SnapshotID != initialized.SnapshotID {
		t.Errorf("after FilesChanged: %+v", status)
	}
	if modules, err := e.Modules(ctx, Filter{}); err != nil || modules.Total != 1 {
		t.Errorf("stale knowledge still answers: %+v, %v", modules, err)
	}
	result, err = e.Synchronize(ctx)
	if err != nil || !result.Reanalyzed || analyzer.analyses != 2 {
		t.Errorf("after FilesChanged: %+v, %v, analyses %d", result, err, analyzer.analyses)
	}
	if status, _ := e.Status(ctx); status.State != StateReady || status.SnapshotID != result.SnapshotID {
		t.Errorf("after Synchronize: %+v", status)
	}

	// Synchronized once, the next call does nothing again.
	if result, err := e.Synchronize(ctx); err != nil || result.Reanalyzed || analyzer.analyses != 2 {
		t.Errorf("second Synchronize: %+v, %v, analyses %d", result, err, analyzer.analyses)
	}
}

func TestSynchronizeKeepsStaleWhenTheAnalysisFails(t *testing.T) {
	analyzer := &fakeAnalyzer{name: "java", supports: true}
	e := &engine{projectPath: "/project", analyzers: []model.Analyzer{analyzer}}
	ctx := context.Background()
	if _, err := e.Initialize(ctx); err != nil {
		t.Fatal(err)
	}
	e.FilesChanged()
	analyzer.analyzeErr = errors.New("the code does not compile")
	if _, err := e.Synchronize(ctx); err == nil {
		t.Fatal("a failed analysis is reported")
	}
	if status, _ := e.Status(ctx); status.State != StateBlockedByBuild {
		t.Errorf("state = %q, want blocked_by_build", status.State)
	}
	// Once the code compiles again, the next Synchronize analyzes it.
	analyzer.analyzeErr = nil
	if result, err := e.Synchronize(ctx); err != nil || !result.Reanalyzed {
		t.Errorf("after the fix: %+v, %v", result, err)
	}
}

// TestQuestionsDuringSynchronize: questions from parallel tasks and a
// re-analysis do not race (run with -race to see).
func TestQuestionsDuringSynchronize(t *testing.T) {
	analyzer := &fakeAnalyzer{name: "java", supports: true, knowledge: fakeKnowledge{modules: []model.Module{fakeModule{name: "order"}}}}
	e := &engine{projectPath: "/project", analyzers: []model.Analyzer{analyzer}}
	ctx := context.Background()
	if _, err := e.Initialize(ctx); err != nil {
		t.Fatal(err)
	}
	var group sync.WaitGroup
	for i := 0; i < 20; i++ {
		group.Add(2)
		go func() {
			defer group.Done()
			if modules, err := e.Modules(ctx, Filter{}); err != nil || modules.Total != 1 {
				t.Errorf("Modules during Synchronize: %+v, %v", modules, err)
			}
		}()
		go func() {
			defer group.Done()
			e.FilesChanged()
			if _, err := e.Synchronize(ctx); err != nil {
				t.Errorf("Synchronize: %v", err)
			}
		}()
	}
	group.Wait()
}
