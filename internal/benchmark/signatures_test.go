package benchmark

import (
	"slices"
	"strings"
	"testing"
)

func TestInfrastructureSignature(t *testing.T) {
	var trace strings.Builder
	trace.WriteString("org.springframework.beans.factory.BeanCreationException: Error creating bean dataSource\n")
	for i := 0; i < 14; i++ {
		trace.WriteString("\tat org.springframework.Frame.call(Frame.java:1)\n")
	}
	trace.WriteString("Caused by: java.lang.IllegalStateException: Could not find a valid Docker environment. Please see logs and check configuration\n")
	if got := InfrastructureSignature(trace.String()); got != "Could not find a valid Docker environment" {
		t.Errorf("got %q", got)
	}
	if got := InfrastructureSignature("org.opentest4j.AssertionFailedError: expected 3 but was 0"); got != "" {
		t.Errorf("an assertion is no infrastructure: %q", got)
	}
}

func TestIsAwaitTimeout(t *testing.T) {
	if !IsAwaitTimeout("org.awaitility.core.ConditionTimeoutException: Condition was not fulfilled within 20 seconds.") {
		t.Error("awaitility's exception is a timeout")
	}
	if !IsAwaitTimeout("java.lang.AssertionError: the card did not reach the expected state within 20 s: reviewCount 0") {
		t.Error("the fixtures' phrase is a timeout")
	}
	if IsAwaitTimeout("org.opentest4j.AssertionFailedError: expected 4.33 but was 4.00") {
		t.Error("a value mismatch is no timeout")
	}
}

func TestCandidateFrames(t *testing.T) {
	text := "java.lang.IllegalStateException: boom\n" +
		"\tat com.example.demo.catalog.internal.application.live.ExcursionSocialProofProvider.reviewStats(ExcursionSocialProofProvider.java:52)\n" +
		"\tat com.example.demo.BenchmarkZ1ABehaviorTests.p4_figuresReachTheCard(BenchmarkZ1ABehaviorTests.java:80)\n" +
		"\tat com.example.demo.BenchmarkZ1Diagnostic$Inner.run(BenchmarkZ1Diagnostic.java:9)\n" +
		"\tat com.example.demo.review.ReviewServiceTest.helper(ReviewServiceTest.java:3)\n" +
		"\tat org.springframework.Frame.call(Frame.java:1)\n"
	want := []string{"com.example.demo.catalog.internal.application.live.ExcursionSocialProofProvider.reviewStats(ExcursionSocialProofProvider.java:52)"}
	if got := CandidateFrames(text, "com.example.demo"); !slices.Equal(got, want) {
		t.Errorf("got %v", got)
	}
	if got := CandidateFrames("org.opentest4j.AssertionFailedError: x\n\tat org.junit.Assert.fail(Assert.java:1)", "com.example.demo"); len(got) != 0 {
		t.Errorf("no project frame: %v", got)
	}
}
