package discovery

import (
	"strings"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/appmodule"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/config"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/fixtures"
)

func TestDependencyKinds(t *testing.T) {
	files := fixtures.Parse(map[string]string{
		"ShopApplication.java": `package com.shop;
class ShopApplication {}`,
		"payment/PaymentService.java": `package com.shop.payment;
public class PaymentService {}`,
		"payment/PaymentEvent.java": `package com.shop.payment;
public record PaymentEvent(String id) {}`,
		"customer/Customer.java": `package com.shop.customer;
@Entity
public class Customer {}`,
		"stock/StockLevel.java": `package com.shop.stock;
public record StockLevel(int amount) {}`,
		"mail/MailSender.java": `package com.shop.mail;
public class MailSender {}`,
		"report/ReportFormat.java": `package com.shop.report;
public class ReportFormat {}`,
		// A component with one constructor: payment is injected.
		"order/OrderService.java": `package com.shop.order;
import com.shop.payment.PaymentService;
import com.shop.customer.Customer;
import com.shop.stock.StockLevel;
@Service
class OrderService {
    private final PaymentService payments;
    OrderService(PaymentService payments) { this.payments = payments; }
    void place(Customer customer, StockLevel level) { }
}`,
		// A listener method: payment events are listened to.
		"order/PaymentListener.java": `package com.shop.order;
import com.shop.payment.PaymentEvent;
class PaymentListener {
    @ApplicationModuleListener
    void on(PaymentEvent event) { }
}`,
		// Lombok writes the constructor of the final field.
		"order/Notifier.java": `package com.shop.order;
import com.shop.mail.MailSender;
@Component
@RequiredArgsConstructor
class Notifier {
    private final MailSender sender;
    private static final int LIMIT = 3;
}`,
		// Not a component: its constructor parameter is a plain use.
		"order/Report.java": `package com.shop.order;
import com.shop.report.ReportFormat;
class Report {
    Report(ReportFormat format) { }
}`,
	})

	modules := Read("com.shop", config.StrategyDirectSubPackages, files)
	var order appmodule.Module
	for _, m := range modules {
		if m.Name == "order" {
			order = m
		}
	}
	got := map[string]string{}
	for _, d := range order.Dependencies {
		got[d.Target] = strings.Join(d.Kinds, ",")
	}
	want := map[string]string{
		"payment":  "event_listener,uses_component", // default is left out next to them
		"customer": "entity",
		"stock":    "default",
		"mail":     "uses_component",
		"report":   "default",
	}
	for target, kinds := range want {
		if got[target] != kinds {
			t.Errorf("order -> %s: kinds %q, want %q", target, got[target], kinds)
		}
	}
}
