package com.example.demo.credit.internal.web.customer;

import com.example.demo.credit.internal.queries.CreditStatementReader;
import com.example.demo.credit.internal.queries.CreditStatementView;
import com.example.demo.security.CurrentCustomer;
import com.example.demo.security.UserRole;
import com.example.demo.shared.domain.money.Currency;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The customer reads their own credit.
 *
 * <p>Their own, always: the account is looked up from the authenticated principal and never from a path
 * variable, so there is no id to change and nothing to probe.
 *
 * <p>A statement rather than a balance, because a balance cannot answer what people ask when money seems to
 * have moved on its own — an expired gift, a hold taken by a checkout still open in another tab, a refund that
 * went back onto the lot it came from. Every one of those is a line here.
 */
@RestController
@RequestMapping("/api/customer/credit")
class CustomerCreditController {

    private final CreditStatementReader statements;

    CustomerCreditController(CreditStatementReader statements) {
        this.statements = statements;
    }

    /**
     * Everything the customer holds.
     *
     * @param currency what to show the single spendable figure in — the per-currency balances are unaffected
     *                 by it, because those are the money itself rather than a view of it
     */
    @GetMapping
    CreditStatementView myCredit(@CurrentCustomer UserRole.CustomerRole customer,
            @RequestParam(defaultValue = "EUR") Currency currency) {
        // forOwner, not forCustomer: the freeze history's reasons are the operator's notes, not the
        // customer's reading — their own view says blocked/blockedSince and nothing more about it.
        return statements.forOwner(customer.id(), currency);
    }
}
