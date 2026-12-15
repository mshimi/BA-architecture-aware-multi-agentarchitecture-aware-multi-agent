package version

import (
	"crypto/sha256"
	"encoding/hex"
)

// Prompt is one prompt template, by name: a role's instructions, a message
// of the loop, a tool's description with its schema. cmd collects them
// from the layers that own them.
type Prompt struct {
	Name string
	Text string
}

// PromptHash is the SHA-256 of all prompt templates, as hex, in the order
// given. The task text and the prepared contexts are per run and not part
// of it.
func PromptHash(prompts []Prompt) string {
	hash := sha256.New()
	for _, prompt := range prompts {
		hash.Write([]byte(prompt.Name + "\n" + prompt.Text + "\n"))
	}
	return hex.EncodeToString(hash.Sum(nil))
}
