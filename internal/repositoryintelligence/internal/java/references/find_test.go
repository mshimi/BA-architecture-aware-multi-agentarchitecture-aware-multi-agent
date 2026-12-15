package references

import (
	"slices"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/naming"
	"multi_agent/internal/repositoryintelligence/internal/java/parser"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

func TestCollectNames(t *testing.T) {
	file := parser.Parse("Report.java", `package com.erp.reports;
import com.erp.crm.Deal;
class Report {
    List<Deal> deals;
    void run(Order.Line line) {
        if (status == com.erp.support.enums.TicketStatus.CLOSED) { }
        String s = "Ignored inside a string";
        service.find(x).Other();
    }
}`)

	var names []string
	for _, n := range file.Names {
		names = append(names, n.Name)
	}
	// Not collected: the import line, lowercase names (service.find),
	// strings, and names that start after a dot (.Other).
	want := []string{"Report", "List", "Deal", "Order.Line", "com.erp.support.enums.TicketStatus.CLOSED", "String"}
	if !slices.Equal(names, want) {
		t.Errorf("names = %v\nwant    %v", names, want)
	}
}

func TestFind(t *testing.T) {
	files := []syntax.File{
		parser.Parse("reports/Report.java", `package com.erp.reports;
import com.erp.crm.Deal;
import com.erp.hrm.*;
import java.util.List;
public class Report {
    List<Deal> deals;
    Employee employee;
    ReportHelper helper;
    Order.Line line;
    Object status = com.erp.support.enums.TicketStatus.CLOSED;
    Report self;
}`),
		parser.Parse("reports/ReportHelper.java", "package com.erp.reports; class ReportHelper {}"),
		parser.Parse("crm/Deal.java", "package com.erp.crm; public class Deal {}"),
		parser.Parse("hrm/Employee.java", "package com.erp.hrm; public class Employee {}"),
		parser.Parse("support/TicketStatus.java", "package com.erp.support.enums; public enum TicketStatus { CLOSED }"),
		parser.Parse("reports/Order.java", "package com.erp.reports; public class Order { public record Line() {} }"),
	}

	type ref struct{ to, via string }
	var got []ref
	for _, r := range Find(files) {
		if r.From != "com.erp.reports.Report" {
			t.Errorf("unexpected reference from %s", r.From)
		}
		got = append(got, ref{r.To, r.Via})
	}

	// java.util.List is not a project type; Report using itself is skipped.
	want := []ref{
		{"com.erp.crm.Deal", naming.ViaImport},
		{"com.erp.hrm.Employee", naming.ViaWildcardImport},
		{"com.erp.reports.ReportHelper", naming.ViaSamePackage},
		{"com.erp.reports.Order.Line", naming.ViaSamePackage},
		{"com.erp.support.enums.TicketStatus", naming.ViaFullName},
	}
	if !slices.Equal(got, want) {
		t.Errorf("references = %+v\nwant         %+v", got, want)
	}
}

func TestReferenceBelongsToInnermostType(t *testing.T) {
	files := []syntax.File{
		parser.Parse("Outer.java", `package p;
class Outer {
    static class Inner {
        Helper helper;
    }
}`),
		parser.Parse("Helper.java", "package p; class Helper {}"),
	}
	references := Find(files)
	if len(references) != 1 || references[0].From != "p.Outer.Inner" || references[0].Line != 4 {
		t.Errorf("references = %+v", references)
	}
}

func TestImportTypeName(t *testing.T) {
	cases := map[syntax.Import]string{
		{Name: "com.shop.Order"}:                                 "com.shop.Order",
		{Name: "com.shop.Order.create", Static: true}:            "com.shop.Order",
		{Name: "com.shop.*", Wildcard: true}:                     "com.shop.*",
		{Name: "com.shop.Order.*", Static: true, Wildcard: true}: "com.shop.Order",
	}
	for imported, want := range cases {
		if got := imported.TypeName(); got != want {
			t.Errorf("TypeName(%+v) = %q, want %q", imported, got, want)
		}
	}
}
