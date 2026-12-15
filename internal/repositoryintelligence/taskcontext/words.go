package taskcontext

import (
	"strings"
	"unicode"
)

// stopWords are words of a task that say nothing about where in the code
// it is: English words, and words that are part of many type names.
var stopWords = map[string]bool{
	"about": true, "after": true, "also": true, "change": true, "class": true, "code": true, "create": true,
	"each": true, "extract": true, "field": true, "from": true, "have": true, "into": true, "make": true,
	"method": true, "methods": true, "module": true, "modules": true, "move": true, "only": true, "out": true,
	"rename": true, "should": true, "test": true, "tests": true, "that": true, "their": true, "them": true,
	"then": true, "there": true, "this": true, "type": true, "used": true, "uses": true, "using": true,
	"when": true, "with": true, "without": true, "would": true, "keep": true, "must": true, "does": true,
	"service": true, "services": true, "controller": true, "repository": true, "impl": true, "handler": true,
	"handling": true, "event": true, "events": true, "dedicated": true, "inside": true, "instead": true,
	"constant": true, "value": true, "update": true, "usages": true, "added": true, "adds": true, "check": true,
	"line": true, "lines": true, // "line 17" in a planned goal
}

// keyword is a word of the task that may be part of type names.
type keyword struct {
	lower string // for matching: lower case, plural "s" removed
	word  string // as the task writes it, for the reason in the context
}

// keywords are the words of a task that may be part of type names: at
// least four letters and not stop words. Paths are left out: their folders
// ("application", "internal") are not what the task is about, and the type
// of a file is found by its name. Words that name a place, not a type, are
// left out too (see placeWords).
func keywords(task string) []keyword {
	var prose []string
	for _, field := range strings.Fields(task) {
		if !strings.ContainsAny(field, `/\`) {
			prose = append(prose, field)
		}
	}
	places := placeWords(task)
	var list []keyword
	seen := map[string]bool{}
	for _, word := range strings.FieldsFunc(strings.Join(prose, " "), func(r rune) bool { return !unicode.IsLetter(r) }) {
		lower := strings.ToLower(word)
		if len(lower) < 4 || stopWords[lower] || places[lower] || hasInnerCapital(word) {
			continue
		}
		if len(lower) > 4 && strings.HasSuffix(lower, "s") && !strings.HasSuffix(lower, "ss") {
			lower = strings.TrimSuffix(lower, "s")
		}
		if !seen[lower] {
			seen[lower] = true
			list = append(list, keyword{lower: lower, word: word})
		}
	}
	return list
}

// placeWords are the words a task uses for a place in the code, not for a
// type: module names ("the catalog module", "the orders module's") and words
// the task writes only inside a package name ("bookstore" in
// com.sivalabs.bookstore.catalog.api). In the D2 pilot they brought
// CatalogExceptionHandler, BookStoreApplication and AdminOrderWebController
// into the context. The modules part of the context covers the places.
func placeWords(task string) map[string]bool {
	fields := strings.Fields(task)
	inPackage := map[string]bool{}
	plain := map[string]bool{}
	places := map[string]bool{}
	for i, field := range fields {
		written := strings.Trim(field, "`'\"()[]{},;:.!?")
		word := strings.ToLower(written)
		if next := i + 1; next < len(fields) && strings.HasPrefix(strings.ToLower(fields[next]), "module") {
			places[word] = true
		}
		if isPackageName(written) {
			for _, part := range strings.Split(word, ".") {
				inPackage[part] = true
			}
			continue
		}
		plain[word] = true
	}
	for word := range inPackage {
		if !plain[word] {
			places[word] = true
		}
	}
	return places
}

// isPackageName says whether a word is a package name: at least two parts
// separated by dots, all small letters, like com.shop.order. A type with a
// method (OrderService.place) is none.
func isPackageName(word string) bool {
	parts := strings.Split(word, ".")
	if len(parts) < 2 {
		return false
	}
	for _, part := range parts {
		if part == "" || strings.IndexFunc(part, func(r rune) bool { return !unicode.IsLower(r) && !unicode.IsDigit(r) && r != '_' }) >= 0 {
			return false
		}
	}
	return true
}

// hasInnerCapital says whether a word has a capital after its first letter,
// like OrderWebController or createOrder. Such a word is a name, which the
// name rules handle; as a keyword it would also find every type that
// contains it (AdminOrderWebController, CreateOrderCmd).
func hasInnerCapital(word string) bool {
	return len(word) > 1 && strings.IndexFunc(word[1:], unicode.IsUpper) >= 0
}

// isCamelCase says whether a word starts small and has a capital inside,
// like placeHold.
func isCamelCase(word string) bool {
	if word == "" || !unicode.IsLower(rune(word[0])) {
		return false
	}
	return strings.IndexFunc(word, unicode.IsUpper) > 0
}

// simpleName is the last part of a qualified name: example.borrow.Hold → Hold.
func simpleName(qualified string) string {
	return qualified[strings.LastIndexAny(qualified, "./")+1:]
}
