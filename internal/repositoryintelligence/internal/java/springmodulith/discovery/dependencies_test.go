package discovery

import (
	"slices"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/appmodule"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/config"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/fixtures"
)

func TestDependencies(t *testing.T) {
	files := fixtures.Parse(map[string]string{
		"ShopApplication.java": `package com.shop;
import com.shop.order.Order;
class ShopApplication {}`,
		"order/OrderService.java": `package com.shop.order;

import java.util.List;
import com.shop.order.internal.Repo;
import com.shop.payment.PaymentService;
import static com.shop.payment.Money.of;
import com.shop.shared.*;
import com.shop.TimeConfig;
class OrderService {}`,
		"order/internal/Repo.java":    "package com.shop.order.internal; class Repo {}",
		"payment/PaymentService.java": "package com.shop.payment; class PaymentService {}",
		"shared/Page.java":            "package com.shop.shared; class Page {}",
	})

	modules := Read("com.shop", config.StrategyDirectSubPackages, files)
	order := modules[0]

	var targets []string
	for _, d := range order.Dependencies {
		targets = append(targets, d.Target)
	}
	// Not counted: java.util (outside the project), order.internal (same
	// module), TimeConfig (base package, no module).
	if !slices.Equal(targets, []string{"payment", "shared"}) {
		t.Fatalf("order depends on %v, want [payment shared]", targets)
	}

	payment := order.Dependencies[0]
	want := []appmodule.Reference{
		{File: "order/OrderService.java", Line: 5, Type: "com.shop.payment.PaymentService"},
		{File: "order/OrderService.java", Line: 6, Type: "com.shop.payment.Money"},
	}
	if !slices.Equal(payment.References, want) {
		t.Errorf("references = %+v\nwant         %+v", payment.References, want)
	}

	// The application class is in no module, so its import adds nothing.
	for _, m := range modules {
		if m.Name == "order" {
			continue
		}
		if len(m.Dependencies) != 0 {
			t.Errorf("%s should have no dependencies: %+v", m.Name, m.Dependencies)
		}
	}
}

// TestDependenciesFromQualifiedNames: a type of another module written in
// full, without an import, is a dependency too (a field, a listener
// parameter, a type argument), as Spring Modulith sees it in the compiled
// classes. The listener parameter gives the dependency its event_listener
// kind.
func TestDependenciesFromQualifiedNames(t *testing.T) {
	files := fixtures.Parse(map[string]string{
		"ShopApplication.java": "package com.shop; class ShopApplication {}",
		"order/OrderService.java": `package com.shop.order;

class OrderService {
    private final com.shop.payment.internal.Gateway gateway;
    private final java.util.List<com.shop.payment.Money> amounts = null;

    OrderService(com.shop.payment.internal.Gateway gateway) { this.gateway = gateway; }

    @org.springframework.modulith.events.ApplicationModuleListener
    void on(com.shop.payment.PaymentEvent event) {}
}`,
		"payment/PaymentEvent.java":     "package com.shop.payment; public record PaymentEvent(String id) {}",
		"payment/Money.java":            "package com.shop.payment; public class Money {}",
		"payment/internal/Gateway.java": "package com.shop.payment.internal; public class Gateway {}",
	})

	modules := Read("com.shop", config.StrategyDirectSubPackages, files)
	var order appmodule.Module
	for _, m := range modules {
		if m.Name == "order" {
			order = m
		}
	}
	if len(order.Dependencies) != 1 || order.Dependencies[0].Target != "payment" {
		t.Fatalf("order depends on %+v, want payment", order.Dependencies)
	}
	var types []string
	for _, reference := range order.Dependencies[0].References {
		types = append(types, reference.Type)
	}
	slices.Sort(types)
	want := []string{"com.shop.payment.Money", "com.shop.payment.PaymentEvent", "com.shop.payment.internal.Gateway"}
	if !slices.Equal(types, want) {
		t.Errorf("referenced types %v, want %v", types, want)
	}
	if !slices.Contains(order.Dependencies[0].Kinds, "event_listener") {
		t.Errorf("kinds %v, want event_listener among them", order.Dependencies[0].Kinds)
	}
}
