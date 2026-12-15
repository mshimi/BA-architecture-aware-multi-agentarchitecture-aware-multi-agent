package llm

// Response is the model's answer to a Request.
type Response struct {
	Message    Message // role assistant: the text and the tool calls
	StopReason StopReason
	Usage      Usage
}

// StopReason says why the model stopped writing.
type StopReason string

const (
	StopEnd       StopReason = "end"        // the model is done
	StopToolUse   StopReason = "tool_use"   // the model waits for the results of its tool calls
	StopMaxTokens StopReason = "max_tokens" // the answer was cut at MaxTokens
	StopRefusal   StopReason = "refusal"    // the model or the provider's filter refused
	StopOther     StopReason = "other"
)

// Usage counts the tokens of one call, the same way for every provider,
// for the experiment's token counts.
type Usage struct {
	// InputTokens are all tokens the model read, cached ones included.
	InputTokens int

	// CachedTokens are the part of InputTokens read from the provider's
	// prompt cache, which costs less.
	CachedTokens int

	OutputTokens int
}

// Counted are the tokens a budget counts: new input and output. Cached
// input is left out: it is the conversation sent again, which costs about a
// tenth, and counting it made long but cheap conversations hit the limit.
func (u Usage) Counted() int {
	return u.InputTokens - u.CachedTokens + u.OutputTokens
}

// Add sums up the usage of several calls.
func (u Usage) Add(other Usage) Usage {
	return Usage{
		InputTokens:  u.InputTokens + other.InputTokens,
		CachedTokens: u.CachedTokens + other.CachedTokens,
		OutputTokens: u.OutputTokens + other.OutputTokens,
	}
}
