package properties

// Lookup returns the value of a key, as written (placeholders included).
func (p Properties) Lookup(key string) (string, bool) {
	for _, file := range p.files {
		var value string
		var found bool
		if file.yaml {
			value, found = ValueInYAML(file.text, key)
		} else {
			value, found = ValueInProperties(file.text, key)
		}
		if found {
			return value, true
		}
	}
	return "", false
}
