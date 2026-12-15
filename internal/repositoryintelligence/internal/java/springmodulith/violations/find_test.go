package violations

import (
	"context"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/sources"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/config"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/discovery"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/fixtures"
	"multi_agent/internal/repositoryintelligence/internal/testsupport"
)

// kindsOf lists the kind and modules of each violation, for short asserts.
func kindsOf(violations []Violation) []string {
	var result []string
	for _, v := range violations {
		result = append(result, v.Kind+" "+v.Source+"->"+v.Target)
	}
	return result
}

func TestNoViolations(t *testing.T) {
	files := fixtures.Parse(map[string]string{
		"order/Order.java":     "package com.shop.order; import com.shop.payment.Payment; public class Order {}",
		"payment/Payment.java": "package com.shop.payment; public class Payment {}",
	})
	violations := Find(discovery.Read("com.shop", config.StrategyDirectSubPackages, files))
	if len(violations) != 0 {
		t.Errorf("violations = %v", kindsOf(violations))
	}
}

func TestCycle(t *testing.T) {
	files := fixtures.Parse(map[string]string{
		"order/Order.java":     "package com.shop.order; import com.shop.payment.Payment; public class Order {}",
		"payment/Payment.java": "package com.shop.payment; import com.shop.billing.Bill; public class Payment {}",
		"billing/Bill.java":    "package com.shop.billing; import com.shop.order.Order; public class Bill {}",
		"report/Report.java":   "package com.shop.report; import com.shop.order.Order; public class Report {}",
	})

	violations := Find(discovery.Read("com.shop", config.StrategyDirectSubPackages, files))

	// One violation for the whole group; report uses the cycle but is not in it.
	if len(violations) != 1 || violations[0].Kind != Cycle {
		t.Fatalf("violations = %v", kindsOf(violations))
	}
	want := "cycle between modules billing, order, payment, e.g. billing -> order -> payment -> billing"
	if violations[0].Description != want {
		t.Errorf("description = %q\nwant          %q", violations[0].Description, want)
	}
}

func TestCycleThroughOpenModuleIsIgnored(t *testing.T) {
	files := fixtures.Parse(map[string]string{
		"currency/Currency.java":   "package com.shop.currency; import com.shop.shared.Money; public class Currency {}",
		"shared/package-info.java": "@ApplicationModule(type = Type.OPEN) package com.shop.shared;",
		"shared/Money.java":        "package com.shop.shared; import com.shop.currency.Currency; public class Money {}",
	})

	violations := Find(discovery.Read("com.shop", config.StrategyDirectSubPackages, files))
	if len(violations) != 0 {
		t.Errorf("a cycle through an open module must not be reported: %v", kindsOf(violations))
	}
}

func TestInternalAccess(t *testing.T) {
	files := fixtures.Parse(map[string]string{
		"order/Order.java": `package com.shop.order;
import com.shop.payment.Payment;
import com.shop.payment.internal.PaymentRepository;
public class Order {}`,
		"payment/Payment.java":                    "package com.shop.payment; public class Payment {}",
		"payment/internal/PaymentRepository.java": "package com.shop.payment.internal; public class PaymentRepository {}",
		// Internals of an open module may be used.
		"order/Report.java":        "package com.shop.order; import com.shop.shared.web.Page; class Report {}",
		"shared/package-info.java": "@ApplicationModule(type = Type.OPEN) package com.shop.shared;",
		"shared/web/Page.java":     "package com.shop.shared.web; public class Page {}",
	})

	violations := Find(discovery.Read("com.shop", config.StrategyDirectSubPackages, files))

	if len(violations) != 1 || violations[0].Kind != InternalAccess {
		t.Fatalf("violations = %v", kindsOf(violations))
	}
	v := violations[0]
	if v.Source != "order" || v.Target != "payment" || len(v.References) != 1 ||
		v.References[0].Type != "com.shop.payment.internal.PaymentRepository" || v.References[0].Line != 3 {
		t.Errorf("violation = %+v", v)
	}
}

func TestNotAllowed(t *testing.T) {
	files := fixtures.Parse(map[string]string{
		"channel/package-info.java": `@ApplicationModule(allowedDependencies = {"shared", "order::api"})
package com.shop.channel;`,
		"channel/Channel.java": `package com.shop.channel;
import com.shop.shared.Money;
import com.shop.order.api.OrderApi;
import com.shop.order.Order;
import com.shop.payment.Payment;
public class Channel {}`,
		"shared/Money.java":           "package com.shop.shared; public record Money(long cents) {}",
		"order/Order.java":            "package com.shop.order; public class Order {}",
		"order/api/package-info.java": "@NamedInterface(\"api\") package com.shop.order.api;",
		"order/api/OrderApi.java":     "package com.shop.order.api; public interface OrderApi {}",
		"payment/Payment.java":        "package com.shop.payment; public class Payment {}",
	})

	violations := Find(discovery.Read("com.shop", config.StrategyDirectSubPackages, files))

	// shared: allowed. order::api: allowed. order's own API: not in the
	// list, only order::api is. payment: not in the list at all.
	got := kindsOf(violations)
	want := []string{"not_allowed channel->order", "not_allowed channel->payment"}
	if len(got) != len(want) || got[0] != want[0] || got[1] != want[1] {
		t.Fatalf("violations = %v, want %v", got, want)
	}
	if violations[0].References[0].Type != "com.shop.order.Order" {
		t.Errorf("order violation should point at Order: %+v", violations[0].References)
	}
}

func TestIsAllowed(t *testing.T) {
	cases := []struct {
		allowed    []string
		interfaces []string // interfaces through which the used type is visible
		want       bool
	}{
		{[]string{"order"}, []string{""}, true},
		{[]string{"order"}, []string{"api"}, false},
		{[]string{"order::api"}, []string{"api"}, true},
		{[]string{"order :: api"}, []string{"api"}, true},
		{[]string{"order::api"}, []string{""}, false},
		{[]string{"order::*"}, []string{"spi"}, true},
		{[]string{"payment"}, []string{""}, false},
		{[]string{}, []string{""}, false},
	}
	for _, c := range cases {
		if got := isAllowed(c.allowed, "order", c.interfaces); got != c.want {
			t.Errorf("isAllowed(%v, order, %v) = %v, want %v", c.allowed, c.interfaces, got, c.want)
		}
	}
}

func TestViolationsSampleProject(t *testing.T) {
	sample := testsupport.SamplePath(t, "notjusttours")
	project, err := config.Detect(context.Background(), sample)
	if err != nil {
		t.Fatal(err)
	}
	files, err := sources.Read(project.Java)
	if err != nil {
		t.Fatal(err)
	}

	// Spring Modulith's own detectViolations() reports none for this project.
	violations := Find(discovery.Read(project.BasePackage, config.StrategyDirectSubPackages, files))
	for _, v := range violations {
		t.Logf("%s: %s", v.Kind, v.Description)
	}
	if len(violations) != 0 {
		t.Errorf("found %d violations, Spring Modulith finds 0", len(violations))
	}
}
