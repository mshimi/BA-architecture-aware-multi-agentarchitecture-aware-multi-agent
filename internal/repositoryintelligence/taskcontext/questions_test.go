package taskcontext

import (
	"strings"
	"testing"

	ri "multi_agent/internal/repositoryintelligence"
)

func TestQuestionsNameTheMethodsOfTheTask(t *testing.T) {
	built := TaskContext{Types: []Type{
		{Name: "com.shop.catalog.ProductApi", Methods: []ri.Method{{Name: "ProductApi", Kind: "constructor"}, {Name: "getByCode"}, {Name: "list"}}},
		{Name: "com.shop.catalog.domain.ProductService", Methods: []ri.Method{{Name: "getByCode"}, {Name: "getByCodeAdmin"}}},
		{Name: "com.shop.catalog.domain.ProductRepository", Methods: []ri.Method{{Name: "findByCode"}}},
	}}
	task := "Rename the method `getByCode(String)` of the catalog module's public `ProductApi` to `findByCode(String)`."
	text := Questions(built, task)
	for _, want := range []string{
		`ri_trace {"target": "ProductApi.getByCode", "callers": 2}`,
		`ri_tests {"target": "ProductApi.getByCode"}`,
		`ri_modules {"detail": "full"}`,
		`ri_violations {}`,
	} {
		if !strings.Contains(text, want) {
			t.Errorf("the questions have no %s:\n%s", want, text)
		}
	}
	// The task names ProductApi with getByCode: methods of the same name in
	// other types (and the new name findByCode) are not part of it.
	for _, unwanted := range []string{"ProductApi.list", "getByCodeAdmin", "ProductApi.ProductApi",
		"ProductService.getByCode", "ProductRepository.findByCode"} {
		if strings.Contains(text, unwanted) {
			t.Errorf("%s is not named in the task:\n%s", unwanted, text)
		}
	}
}

func TestQuestionsByMethodNameWhenNoTypeIsNamed(t *testing.T) {
	built := TaskContext{Types: []Type{
		{Name: "com.shop.OrderService", Methods: []ri.Method{{Name: "place"}, {Name: "cancel"}}},
		{Name: "com.shop.CartService", Methods: []ri.Method{{Name: "place"}}},
	}}
	text := Questions(built, "Make place faster everywhere.")
	for _, want := range []string{`"target": "OrderService.place"`, `"target": "CartService.place"`} {
		if !strings.Contains(text, want) {
			t.Errorf("without a named type every method named place counts; no %s:\n%s", want, text)
		}
	}
	if strings.Contains(text, "cancel") {
		t.Errorf("cancel is not named:\n%s", text)
	}
}

func TestQuestionsWithoutNamedMethods(t *testing.T) {
	built := TaskContext{Types: []Type{{Name: "com.shop.Order", Methods: []ri.Method{{Name: "total"}}}}}
	text := Questions(built, "Make the shop faster.")
	if strings.Contains(text, "ri_trace") || !strings.Contains(text, "ri_modules") {
		t.Errorf("without a named method only the general questions:\n%s", text)
	}
}

func TestQuestionsAskWhoUsesANamedType(t *testing.T) {
	built := TaskContext{Types: []Type{
		{Name: "com.shop.catalog.ProductApi", Methods: []ri.Method{{Name: "getByCode"}}},
		{Name: "com.shop.catalog.ProductDto", Methods: []ri.Method{{Name: "getDisplayName"}}},
		{Name: "com.shop.catalog.web.CatalogExceptionHandler", Methods: []ri.Method{{Name: "handle"}}},
	}}
	// The D2 task: it names two types and no method.
	task := "The catalog module exposes `ProductApi` and `ProductDto` in its root package. Move both into a new package `com.shop.catalog.api`."
	text := Questions(built, task)
	for _, want := range []string{`ri_trace {"target": "ProductApi"}`, `ri_trace {"target": "ProductDto"}`} {
		if !strings.Contains(text, want) {
			t.Errorf("the questions have no %s:\n%s", want, text)
		}
	}
	if strings.Contains(text, "CatalogExceptionHandler") || strings.Contains(text, "ri_tests") {
		t.Errorf("only the named types:\n%s", text)
	}

	// A type a method question is about gets no second question.
	text = Questions(built, "Rename getByCode of ProductApi to findByCode.")
	if strings.Contains(text, `ri_trace {"target": "ProductApi"}`) || !strings.Contains(text, `"target": "ProductApi.getByCode"`) {
		t.Errorf("the method question is enough:\n%s", text)
	}
}
