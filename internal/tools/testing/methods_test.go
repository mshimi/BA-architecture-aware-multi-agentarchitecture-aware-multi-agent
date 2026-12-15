package testing

import (
	"strings"
	"testing"
)

// TestMethodsKeepTheWholeFailure: the per-method results name class and
// method, cut the parameters of a parameterized test off, and keep the
// whole failure text next to the short message run_tests shows.
func TestMethodsKeepTheWholeFailure(t *testing.T) {
	var trace strings.Builder
	trace.WriteString("org.springframework.beans.factory.BeanCreationException: boot failed\n")
	for i := 0; i < 20; i++ {
		trace.WriteString("\tat org.springframework.Frame.call(Frame.java:1)\n")
	}
	trace.WriteString("Caused by: java.lang.IllegalStateException: Could not find a valid Docker environment\n")
	outcomes := []testOutcome{
		{name: "com.shop.CartTest#removes(String)", class: "com.shop.CartTest", status: "failed", message: "short", full: "short"},
		{name: "com.shop.BootTest#boots", class: "com.shop.BootTest", status: "error", message: firstLines(trace.String(), maxFailureLines), full: trace.String()},
		{name: "com.shop.CartTest#adds", class: "com.shop.CartTest", status: "passed"},
	}
	methods := methodsOf(outcomes)
	if len(methods) != 3 || methods[0].Class != "com.shop.BootTest" || methods[1].Method != "adds" || methods[2].Method != "removes" {
		t.Fatalf("methods: %+v", methods)
	}
	boot := methods[0]
	if !strings.Contains(boot.Text, "Could not find a valid Docker environment") || strings.Contains(boot.Message, "Could not find") {
		t.Errorf("the whole text keeps the cause, the message is cut:\n%s\n---\n%s", boot.Message, boot.Text)
	}
	summary := Summary{Methods: methods}
	if removes, ok := summary.Method("CartTest", "removes"); !ok || removes.Status != "failed" {
		t.Errorf("by simple name: %+v %v", removes, ok)
	}
	if _, ok := summary.Method("com.shop.CartTest", "missing"); ok {
		t.Error("a method that did not run is not found")
	}
	if name := methodName(testOutcome{name: "shop/order/TestPlace"}); name != "TestPlace" {
		t.Errorf("Go test name: %q", name)
	}
}
