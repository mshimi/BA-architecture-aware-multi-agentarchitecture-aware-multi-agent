package testsupport

import (
	"encoding/json"
	"sort"
)

// CanonicalJSON returns value as indented JSON in which every list is
// sorted. Two results with the same items in a different order give the
// same text. Use it to check that an answer does not depend on the order
// of the input; use plain JSON to check that the order itself is stable.
func CanonicalJSON(value any) (string, error) {
	data, err := json.Marshal(value)
	if err != nil {
		return "", err
	}
	var decoded any
	if err := json.Unmarshal(data, &decoded); err != nil {
		return "", err
	}
	canonical, err := json.MarshalIndent(sortLists(decoded), "", "  ")
	return string(canonical), err
}

// sortLists sorts every list inside a decoded JSON value by the JSON text
// of its items, from the inside out.
func sortLists(value any) any {
	switch v := value.(type) {
	case map[string]any:
		for key, item := range v {
			v[key] = sortLists(item)
		}
		return v
	case []any:
		keys := make([]string, len(v))
		for i, item := range v {
			v[i] = sortLists(item)
			data, _ := json.Marshal(v[i])
			keys[i] = string(data)
		}
		sort.Sort(byKey{v, keys})
		return v
	}
	return value
}

// byKey sorts a list together with the keys of its items.
type byKey struct {
	items []any
	keys  []string
}

func (b byKey) Len() int           { return len(b.items) }
func (b byKey) Less(i, j int) bool { return b.keys[i] < b.keys[j] }
func (b byKey) Swap(i, j int) {
	b.items[i], b.items[j] = b.items[j], b.items[i]
	b.keys[i], b.keys[j] = b.keys[j], b.keys[i]
}
