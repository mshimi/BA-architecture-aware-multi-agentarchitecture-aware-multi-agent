package springmodulith

import (
	"context"
	"errors"
	"os"
	"path/filepath"
	"strings"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/springboot/detect"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/fixtures"
	"multi_agent/internal/repositoryintelligence/internal/testsupport"
)

// withModule adds an application class and one module to a test project.
func withModule(t *testing.T, dir string) string {
	t.Helper()
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/ShopApplication.java", fixtures.ShopApplication)
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/order/Order.java", "package com.shop.order; public class Order {}")
	return dir
}

func TestSupports(t *testing.T) {
	cases := []struct {
		name string
		pom  string
		want bool
	}{
		{"boot and modulith", fixtures.BootParent + fixtures.ModulithDependency, true},
		{"boot only", fixtures.BootParent, false},
		{"modulith without boot", fixtures.ModulithDependency, false},
		{"boot with modulith BOM only", fixtures.BootParent + fixtures.ModulithBomOnly, false},
	}

	analyzer := New()
	for _, c := range cases {
		dir := withModule(t, fixtures.ProjectWithPom(t, "<project>"+c.pom+"</project>"))
		got, err := analyzer.Supports(context.Background(), dir)
		if err != nil {
			t.Fatalf("%s: %v", c.name, err)
		}
		if got != c.want {
			t.Errorf("%s: Supports = %v, want %v", c.name, got, c.want)
		}
	}
}

func TestSupportsNeedsModules(t *testing.T) {
	analyzer := New()
	ctx := context.Background()

	// All code in the base package: no module, so not a modulith.
	flat := fixtures.ProjectWithPom(t, fixtures.ShopPom)
	fixtures.WriteFile(t, flat, "src/main/java/com/shop/ShopApplication.java", fixtures.ShopApplication)
	fixtures.WriteFile(t, flat, "src/main/java/com/shop/Order.java", "package com.shop; public class Order {}")
	if got, _ := analyzer.Supports(ctx, flat); got {
		t.Error("a project without modules must not be a modulith")
	}

	// Explicitly annotated detection, but nothing annotated.
	switchedOff := withModule(t, fixtures.ProjectWithPom(t, fixtures.ShopPom))
	fixtures.WriteFile(t, switchedOff, "src/main/resources/application.properties",
		"spring.modulith.detection-strategy=explicitly-annotated")
	if got, _ := analyzer.Supports(ctx, switchedOff); got {
		t.Error("explicitly-annotated without annotated packages must not be a modulith")
	}

	// The same, with one annotated package: a modulith again.
	fixtures.WriteFile(t, switchedOff, "src/main/java/com/shop/order/package-info.java",
		"@ApplicationModule package com.shop.order;")
	if got, _ := analyzer.Supports(ctx, switchedOff); !got {
		t.Error("explicitly-annotated with an annotated package should be a modulith")
	}

	// No application class: left to the next analyzer, no error.
	empty := fixtures.ProjectWithPom(t, fixtures.ShopPom)
	got, err := analyzer.Supports(ctx, empty)
	if got || err != nil {
		t.Errorf("without application class: Supports = %v, err = %v", got, err)
	}
}

func TestSupportsGradleProject(t *testing.T) {
	dir := t.TempDir()
	build := `plugins {
    id("org.springframework.boot") version "3.3.0"
}
dependencies {
    implementation("org.springframework.modulith:spring-modulith-starter-core")
}
`
	if err := os.WriteFile(filepath.Join(dir, "build.gradle.kts"), []byte(build), 0o644); err != nil {
		t.Fatal(err)
	}
	withModule(t, dir)

	got, err := New().Supports(context.Background(), dir)
	if err != nil {
		t.Fatal(err)
	}
	if !got {
		t.Error("Gradle project with Spring Boot plugin and Modulith dependency should be supported")
	}
}

func TestSupportsProjectWithoutBuildFile(t *testing.T) {
	got, err := New().Supports(context.Background(), t.TempDir())
	if err != nil {
		t.Fatal(err)
	}
	if got {
		t.Error("a directory without build file must not be supported")
	}
}

func TestSupportsSampleProject(t *testing.T) {
	sample := testsupport.SamplePath(t, "notjusttours")
	got, err := New().Supports(context.Background(), sample)
	if err != nil {
		t.Fatal(err)
	}
	if !got {
		t.Error("the sample project uses Spring Boot and Spring Modulith")
	}
}

func TestAnalyzeAndVerify(t *testing.T) {
	dir := fixtures.ProjectWithPom(t, fixtures.ShopPom)
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/ShopApplication.java", fixtures.ShopApplication)
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/order/Order.java", `package com.shop.order;
import com.shop.payment.Payment;
import com.shop.payment.internal.PaymentRepository;
public class Order {}`)
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/payment/Payment.java", "package com.shop.payment; public class Payment {}")
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/payment/internal/PaymentRepository.java",
		"package com.shop.payment.internal; public class PaymentRepository {}")

	analyzer := New()
	ctx := context.Background()

	knowledge, err := analyzer.Analyze(ctx, dir)
	if err != nil {
		t.Fatal(err)
	}

	modules := knowledge.Modules()
	if len(modules) != 2 || modules[0].Name() != "order" || modules[1].Name() != "payment" {
		t.Fatalf("modules = %v", modules)
	}
	order := modules[0]
	if order.BasePackage() != "com.shop.order" {
		t.Errorf("base package = %q", order.BasePackage())
	}
	if len(order.Dependencies()) != 1 || order.Dependencies()[0].Target() != "payment" {
		t.Errorf("order dependencies = %v", order.Dependencies())
	}
	if len(modules[1].ExposedTypes()) != 1 || modules[1].ExposedTypes()[0] != "com.shop.payment.Payment" {
		t.Errorf("payment exposed = %v", modules[1].ExposedTypes())
	}

	// Order uses payment's internal repository.
	if len(knowledge.Violations()) != 1 {
		t.Fatalf("violations = %d, want 1", len(knowledge.Violations()))
	}
	t.Logf("violation: %s", knowledge.Violations()[0].Message())

	// Fix the code, then Verify must see the change.
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/order/Order.java", `package com.shop.order;
import com.shop.payment.Payment;
public class Order {}`)
	violations, err := analyzer.Verify(ctx, dir)
	if err != nil {
		t.Fatal(err)
	}
	if violations == nil || len(violations) != 0 {
		t.Errorf("after the fix: violations = %v, want an empty list", violations)
	}
}

func TestAnalyzeWithoutApplicationClass(t *testing.T) {
	dir := fixtures.ProjectWithPom(t, fixtures.ShopPom)
	_, err := New().Analyze(context.Background(), dir)
	if !errors.Is(err, detect.ErrNoApplicationClass) {
		t.Errorf("err = %v, want ErrNoApplicationClass", err)
	}
}

func TestAnalyzeWarnsWhenChecksAreSwitchedOff(t *testing.T) {
	dir := fixtures.ProjectWithPom(t, fixtures.ShopPom)
	fixtures.WriteFile(t, dir, "src/main/resources/application.properties",
		"spring.modulith.detection-strategy=explicitly-annotated\n")
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/ShopApplication.java", fixtures.ShopApplication)
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/order/Order.java", `package com.shop.order;
import com.shop.payment.internal.PaymentRepository;
public class Order {}`)
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/payment/internal/PaymentRepository.java",
		"package com.shop.payment.internal; public class PaymentRepository {}")
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/billing/package-info.java", "@ApplicationModule package com.shop.billing;")
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/billing/Bill.java", "package com.shop.billing; public class Bill {}")

	knowledge, err := New().Analyze(context.Background(), dir)
	if err != nil {
		t.Fatal(err)
	}

	// Following the setting: only billing is annotated, so only it is checked.
	if len(knowledge.Modules()) != 1 || len(knowledge.Violations()) != 0 {
		t.Errorf("modules = %d, violations = %d, want 1 and 0", len(knowledge.Modules()), len(knowledge.Violations()))
	}

	want := "src/main/resources/application.properties sets spring.modulith.detection-strategy=explicitly-annotated: " +
		"only packages annotated with @ApplicationModule are modules, so 1 module(s) are checked. " +
		"With the default strategy direct-sub-packages there would be 3 module(s) and 1 violation(s)."
	if len(knowledge.Warnings()) != 1 || knowledge.Warnings()[0] != want {
		t.Errorf("warnings = %q\nwant       %q", knowledge.Warnings(), want)
	}
}

func TestAnalyzeWarnsAboutCustomStrategy(t *testing.T) {
	dir := fixtures.ProjectWithPom(t, fixtures.ShopPom)
	fixtures.WriteFile(t, dir, "src/main/resources/application.properties",
		"spring.modulith.detection-strategy=com.shop.MyStrategy\n")
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/ShopApplication.java", fixtures.ShopApplication)
	fixtures.WriteFile(t, dir, "src/main/java/com/shop/order/Order.java", "package com.shop.order; public class Order {}")

	knowledge, err := New().Analyze(context.Background(), dir)
	if err != nil {
		t.Fatal(err)
	}
	if len(knowledge.Modules()) != 1 {
		t.Errorf("the default strategy should be used: %d modules", len(knowledge.Modules()))
	}
	if len(knowledge.Warnings()) != 1 || !strings.Contains(knowledge.Warnings()[0], "com.shop.MyStrategy") {
		t.Errorf("warnings = %q", knowledge.Warnings())
	}
}

func TestVersionWarning(t *testing.T) {
	cases := map[string]bool{
		"2.0.6":                      false,
		"1.3.1":                      false,
		"2.1.1":                      false,
		"2.2.0":                      true,
		"3.0.0-M1":                   true,
		"${spring-modulith.version}": false,
		"":                           false,
	}
	for version, warns := range cases {
		if got := versionWarning(version) != ""; got != warns {
			t.Errorf("versionWarning(%q) warns = %v, want %v", version, got, warns)
		}
	}
}
