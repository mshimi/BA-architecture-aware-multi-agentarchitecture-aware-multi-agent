package benchmark

import (
	"context"
	"io/fs"
	"os"
	"path/filepath"
)

// isSnapshot tells whether source is a snapshot of the project: a folder
// without its own .git, like the copies in test-projects.
func isSnapshot(source string) bool {
	_, err := os.Stat(filepath.Join(source, ".git"))
	return os.IsNotExist(err)
}

// copySnapshot copies the snapshot source to dest byte for byte and makes it
// a repository with one commit "snapshot". The later steps (baseline patch,
// setup, reset of the history) then work as on a clone.
func copySnapshot(ctx context.Context, source, dest string) error {
	if err := copyFolder(source, dest); err != nil {
		return err
	}
	if err := run(ctx, dest, "git", "init", "--quiet"); err != nil {
		return err
	}
	// Keep the line endings of the snapshot (LF), also on Windows.
	if err := run(ctx, dest, "git", "config", "core.autocrlf", "false"); err != nil {
		return err
	}
	if err := run(ctx, dest, "git", "config", "core.eol", "lf"); err != nil {
		return err
	}
	if err := run(ctx, dest, "git", "add", "--all"); err != nil {
		return err
	}
	return run(ctx, dest, "git", "-c", "user.name=benchmark", "-c", "user.email=benchmark@local",
		"commit", "--quiet", "-m", "snapshot")
}

// copyFolder copies every file below source to the same path below dest.
func copyFolder(source, dest string) error {
	return filepath.WalkDir(source, func(path string, entry fs.DirEntry, err error) error {
		if err != nil {
			return err
		}
		relative, err := filepath.Rel(source, path)
		if err != nil {
			return err
		}
		target := filepath.Join(dest, relative)
		if entry.IsDir() {
			return os.MkdirAll(target, 0o755)
		}
		content, err := os.ReadFile(path)
		if err != nil {
			return err
		}
		return os.WriteFile(target, content, 0o644)
	})
}
