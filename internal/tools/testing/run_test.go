package testing

import (
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"testing"
	"time"

	"multi_agent/internal/tools"
	"multi_agent/internal/tools/build"
	"multi_agent/internal/tools/toolstest"
)

func TestTestArgs(t *testing.T) {
	maven := strings.Join(testArgs(build.System{Name: "maven"}, []string{"OrderTest", "CartTest#adds"}), " ")
	if !strings.Contains(maven, "-Dtest=OrderTest,CartTest#adds") || !strings.HasSuffix(maven, " test") {
		t.Errorf("maven: %s", maven)
	}
	gradle := strings.Join(testArgs(build.System{Name: "gradle"}, []string{"CartTest#adds"}), " ")
	if gradle != "--console=plain test --tests CartTest.adds" {
		t.Errorf("gradle: %s", gradle)
	}
	goArgs := strings.Join(testArgs(build.System{Name: "go", Packages: "./..."}, []string{"TestA", "TestB"}), " ")
	if goArgs != "test -count=1 -vet=off -json -run ^(TestA|TestB)$ ./..." {
		t.Errorf("go: %s", goArgs)
	}
	if all := strings.Join(testArgs(build.System{Name: "maven"}, nil), " "); strings.Contains(all, "-Dtest") {
		t.Errorf("all maven tests: %s", all)
	}
}

func TestValidSelector(t *testing.T) {
	for _, good := range []string{"OrderTest", "com.shop.OrderTest", "OrderTest#placesOrder", "*IT", "Outer$Inner", "TestPlace_order"} {
		if !validSelector(good) {
			t.Errorf("%q should be valid", good)
		}
	}
	for _, bad := range []string{"", "-DskipTests", "a b", "Test;rm", "../x", "A#b#c", "Test|x", "--tests"} {
		if validSelector(bad) {
			t.Errorf("%q should be refused", bad)
		}
	}
}

func TestJunitOutcomes(t *testing.T) {
	xml := `<?xml version="1.0" encoding="UTF-8"?>
<testsuite name="com.shop.CartTest" tests="4">
  <testcase name="adds" classname="com.shop.CartTest" time="0.01"/>
  <testcase name="removes" classname="com.shop.CartTest">
    <failure message="expected 1 but was 2" type="org.opentest4j.AssertionFailedError">org.opentest4j.AssertionFailedError: expected 1 but was 2
	at com.shop.CartTest.removes(CartTest.java:20)</failure>
  </testcase>
  <testcase name="loads" classname="com.shop.CartTest">
    <error message="boom" type="java.lang.IllegalStateException"/>
  </testcase>
  <testcase name="later" classname="com.shop.CartTest"><skipped/></testcase>
</testsuite>`
	workspace := toolstest.Workspace(t, map[string]string{
		"target/surefire-reports/TEST-com.shop.CartTest.xml": xml,
		"target/surefire-reports/TEST-com.shop.OldTest.xml":  xml,
	})
	old := filepath.Join(workspace.Root(), "target", "surefire-reports", "TEST-com.shop.OldTest.xml")
	lastHour := time.Now().Add(-time.Hour)
	if err := os.Chtimes(old, lastHour, lastHour); err != nil {
		t.Fatal(err)
	}

	maven := build.System{Name: "maven"}
	outcomes := junitOutcomes(workspace.Root(), reportFolders(maven), time.Now().Add(-time.Minute))
	if len(outcomes) != 4 {
		t.Fatalf("want the 4 tests of this run only, got %+v", outcomes)
	}
	text := report(maven, outcomes, 1, nil, "")
	for _, want := range []string{
		"4 tests (maven): 1 passed, 1 failed, 1 errors, 1 skipped",
		"FAILED com.shop.CartTest#removes\n\torg.opentest4j.AssertionFailedError: expected 1 but was 2\n\t\tat com.shop.CartTest.removes(CartTest.java:20)",
		"ERROR com.shop.CartTest#loads\n\tjava.lang.IllegalStateException: boom",
	} {
		if !strings.Contains(text, want) {
			t.Errorf("report misses %q:\n%s", want, text)
		}
	}
}

func TestGoTestOutcomes(t *testing.T) {
	output := strings.Join([]string{
		`{"Action":"run","Package":"x/cart","Test":"TestAdd"}`,
		`{"Action":"output","Package":"x/cart","Test":"TestAdd","Output":"=== RUN   TestAdd\n"}`,
		`{"Action":"output","Package":"x/cart","Test":"TestAdd","Output":"    cart_test.go:9: want 1, got 2\n"}`,
		`{"Action":"output","Package":"x/cart","Test":"TestAdd","Output":"--- FAIL: TestAdd (0.00s)\n"}`,
		`{"Action":"fail","Package":"x/cart","Test":"TestAdd"}`,
		`{"Action":"pass","Package":"x/cart","Test":"TestRemove"}`,
		`{"Action":"skip","Package":"x/cart","Test":"TestLater"}`,
		`{"Action":"fail","Package":"x/cart"}`,
	}, "\n")
	outcomes := goTestOutcomes(output)
	if len(outcomes) != 3 {
		t.Fatalf("got %+v", outcomes)
	}
	if outcomes[0].name != "x/cart/TestAdd" || outcomes[0].status != "failed" || outcomes[0].message != "cart_test.go:9: want 1, got 2" {
		t.Errorf("got %+v", outcomes[0])
	}
}

func TestReportWithoutTests(t *testing.T) {
	maven := build.System{Name: "maven"}
	errors := []build.CompilerError{{File: "A.java", Line: 3, Message: "cannot find symbol"}}
	if text := report(maven, nil, 1, errors, ""); !strings.Contains(text, "does not compile\n1 compiler errors\nA.java:3: cannot find symbol") {
		t.Errorf("compile failure: %s", text)
	}
	if text := report(maven, nil, 0, nil, ""); !strings.Contains(text, "no tests ran") {
		t.Errorf("no tests: %s", text)
	}
	if text := report(maven, nil, 1, nil, "line 1\nBUILD FAILURE"); !strings.Contains(text, "the build failed") || !strings.Contains(text, "\tBUILD FAILURE") {
		t.Errorf("build failure: %s", text)
	}
}

func TestRunTestsRefusesBadArguments(t *testing.T) {
	catalog := tools.NewCatalog(RunTests{toolstest.Workspace(t, map[string]string{"go.mod": "module x"})})
	for _, args := range []string{`{"tests":["-run=x"]}`, `{"tests":["a b"]}`, `{"timeout_seconds":0,"shell":"ls"}`} {
		if result := toolstest.Call(t, catalog, "run_tests", args); !result.IsError {
			t.Errorf("%s should be refused: %s", args, result.Content)
		}
	}
	if result := toolstest.Call(t, tools.NewCatalog(RunTests{toolstest.Workspace(t, nil)}), "run_tests", `{}`); !result.IsError || !strings.Contains(result.Content, "pom.xml") {
		t.Errorf("no build file: %+v", result)
	}
}

func TestRunTestsWithGo(t *testing.T) {
	if _, err := exec.LookPath("go"); err != nil {
		t.Skip("go is not installed")
	}
	workspace := toolstest.Workspace(t, map[string]string{
		"go.mod":       "module sample\n\ngo 1.22\n",
		"cart/cart.go": "package cart\n\nfunc Add(a, b int) int { return a + b }\n",
		// go vet would complain about this; run_tests runs the tests anyway.
		"cart/format.go": "package cart\n\nimport \"fmt\"\n\nfunc Format() string { return fmt.Sprintf(\"%d\", \"x\") }\n",
		"cart/cart_test.go": "package cart\n\nimport \"testing\"\n\n" +
			"func TestAdd(t *testing.T) {\n\tif Add(1, 1) != 2 {\n\t\tt.Fatal(\"wrong\")\n\t}\n}\n\n" +
			"func TestAddWrong(t *testing.T) {\n\tif Add(1, 1) != 3 {\n\t\tt.Fatalf(\"want 3, got %d\", Add(1, 1))\n\t}\n}\n",
	})
	catalog := tools.NewCatalog(RunTests{workspace})

	all := toolstest.Call(t, catalog, "run_tests", `{}`)
	if all.IsError || !strings.Contains(all.Content, "2 tests (go): 1 passed, 1 failed") ||
		!strings.Contains(all.Content, "FAILED sample/cart/TestAddWrong\n\tcart_test.go:13: want 3, got 2") {
		t.Errorf("all tests:\n%s", all.Content)
	}
	one := toolstest.Call(t, catalog, "run_tests", `{"tests":["TestAdd"]}`)
	if !strings.Contains(one.Content, "1 tests (go): 1 passed, 0 failed") {
		t.Errorf("one test:\n%s", one.Content)
	}

	// Break the code: run_tests names the compiler error.
	broken := filepath.Join(workspace.Root(), "cart", "cart.go")
	if err := os.WriteFile(broken, []byte("package cart\n\nfunc Add(a, b int) int { return a + c }\n"), 0o644); err != nil {
		t.Fatal(err)
	}
	tests := toolstest.Call(t, catalog, "run_tests", `{}`)
	if !strings.Contains(tests.Content, "the tests did not run (go): the code does not compile\n1 compiler errors\ncart/cart.go:3:37: undefined: c") {
		t.Errorf("run_tests on broken code:\n%s", tests.Content)
	}
}

func TestRemoveReports(t *testing.T) {
	workspace := toolstest.Workspace(t, map[string]string{
		"target/surefire-reports/TEST-shop.OrderTest.xml": "<testsuite/>",
		"target/surefire-reports/shop.OrderTest.txt":      "summary",
	})
	removeReports(workspace.Root(), reportFolders(build.System{Name: "maven"}))
	if _, err := os.Stat(filepath.Join(workspace.Root(), "target", "surefire-reports", "TEST-shop.OrderTest.xml")); err == nil {
		t.Error("the old report must be gone")
	}
	if _, err := os.Stat(filepath.Join(workspace.Root(), "target", "surefire-reports", "shop.OrderTest.txt")); err != nil {
		t.Error("only JUnit reports are removed")
	}
}

func TestFailuresAreNeverCut(t *testing.T) {
	var outcomes []testOutcome
	for i := 0; i < 25; i++ {
		outcomes = append(outcomes, testOutcome{name: "com.shop.OrderTest#case" + string(rune('A'+i)), status: "failed",
			message: strings.Repeat("expected 1 but was 2\n", 12)})
	}
	text := report(build.System{Name: "maven"}, outcomes, 1, nil, strings.Repeat("raw output line\n", 20000))
	for i := 0; i < maxListedFailures; i++ {
		if !strings.Contains(text, "FAILED com.shop.OrderTest#case"+string(rune('A'+i))) {
			t.Errorf("failure %d is missing", i)
		}
	}
	if !strings.Contains(text, "... and 5 more failures") || strings.Contains(text, "raw output line") {
		t.Errorf("report:\n%.300s", text)
	}
	if (RunTests{}).Limit().MaxBytes != 0 {
		t.Error("run_tests bounds its own report; the catalog must not cut the failures")
	}
}
