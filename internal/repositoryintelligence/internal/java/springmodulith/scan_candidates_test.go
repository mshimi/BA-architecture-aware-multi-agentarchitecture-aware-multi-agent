package springmodulith

import (
	"context"
	"os"
	"path/filepath"
	"testing"
)

// Throwaway: find candidate projects with violations.
func TestScanCandidates(t *testing.T) {
	root := `C:\Users\Mshim\AppData\Local\Temp\claude\D--programmierung-Go-multi-agent\071bb61f-4236-43f6-866e-e685fba29cdb\scratchpad\candidates`
	repos, _ := os.ReadDir(root)
	for _, repo := range repos {
		dirs := []string{filepath.Join(root, repo.Name())}
		subs, _ := os.ReadDir(dirs[0])
		for _, s := range subs {
			if s.IsDir() && s.Name()[0] != '.' {
				dirs = append(dirs, filepath.Join(dirs[0], s.Name()))
			}
		}
		for _, dir := range dirs {
			supported, _ := New().Supports(context.Background(), dir)
			if !supported {
				continue
			}
			result, err := analyze(context.Background(), dir)
			rel, _ := filepath.Rel(root, dir)
			if err != nil {
				t.Logf("%-55s error: %v", rel, err)
				continue
			}
			t.Logf("%-55s modules=%-3d files=%-4d violations=%d", rel, len(result.modules), result.project.Java.SourceFiles, len(result.violations))
			for _, v := range result.violations {
				t.Logf("      %s: %s", v.Kind, v.Description)
			}
		}
	}
}
