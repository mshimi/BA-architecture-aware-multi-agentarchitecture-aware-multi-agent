package provider

// APIKeyVariable names the environment variable that holds the API key of
// a provider; "" for an unknown provider. The commands read the variable
// and put the key into llm.Config: this package never reads the
// environment itself.
func APIKeyVariable(provider string) string {
	switch provider {
	case "anthropic":
		return "ANTHROPIC_API_KEY"
	case "openai":
		return "OPENAI_API_KEY"
	}
	return ""
}
