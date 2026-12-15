package version

import (
	"crypto/sha256"
	"encoding/hex"
	"io/fs"
	"os"
	"path/filepath"
	"strings"
)

// TaskSetHash is the SHA-256 of a task set folder, as hex: every file
// except the Markdown notes, in path order, as its path and its bytes. It
// covers project.json (with the pinned commit), every task.json (both task
// texts), the patches, the hidden tests, the golden files and the wrong
// solutions.
func TaskSetHash(folder string) (string, error) {
	hash := sha256.New()
	err := filepath.WalkDir(folder, func(path string, entry fs.DirEntry, err error) error {
		if err != nil {
			return err
		}
		if entry.IsDir() || strings.HasSuffix(entry.Name(), ".md") {
			return nil
		}
		relative, err := filepath.Rel(folder, path)
		if err != nil {
			return err
		}
		content, err := os.ReadFile(path)
		if err != nil {
			return err
		}
		hash.Write([]byte(filepath.ToSlash(relative) + "\n"))
		hash.Write(content)
		hash.Write([]byte("\n"))
		return nil
	})
	if err != nil {
		return "", err
	}
	return hex.EncodeToString(hash.Sum(nil)), nil
}
