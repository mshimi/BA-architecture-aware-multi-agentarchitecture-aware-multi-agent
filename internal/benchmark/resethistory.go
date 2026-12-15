package benchmark

import (
	"context"
	"os"
	"path/filepath"
)

// resetHistory replaces the repository's history by one commit "project",
// so that git log, git show and the remote reveal neither the pinned
// commit nor the setup: for a repair task the setup commit would be the
// solution. The working tree stays as it is, and so do the line-ending
// settings of the clone (core.autocrlf, core.eol).
func resetHistory(ctx context.Context, dest string) error {
	gitFolder := filepath.Join(dest, ".git")
	if err := writableAll(gitFolder); err != nil {
		return err
	}
	if err := os.RemoveAll(gitFolder); err != nil {
		return err
	}
	steps := [][]string{
		{"init", "--quiet"},
		{"config", "core.autocrlf", "false"},
		{"config", "core.eol", "lf"},
		{"add", "--all"},
		{"-c", "user.name=benchmark", "-c", "user.email=benchmark@localhost", "commit", "--quiet", "-m", "project"},
	}
	for _, args := range steps {
		if err := run(ctx, dest, "git", args...); err != nil {
			return err
		}
	}
	return nil
}

// writableAll clears the read-only bit of every file under folder: git
// marks its pack files read-only, and os.RemoveAll fails on them on
// Windows.
func writableAll(folder string) error {
	return filepath.WalkDir(folder, func(path string, entry os.DirEntry, err error) error {
		if err != nil {
			return err
		}
		if entry.IsDir() {
			return nil
		}
		return os.Chmod(path, 0o644)
	})
}
