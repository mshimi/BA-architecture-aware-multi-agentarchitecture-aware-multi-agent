package com.example.demo.credit.internal;

import com.example.demo.credit.CustomerCreditAccount;
import com.example.demo.credit.internal.application.UsableCreditPerCustomer;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class CustomerCreditAccountImpl implements CustomerCreditAccount {


    private final UsableCreditPerCustomer creditPerCustomer;

    public CustomerCreditAccountImpl(UsableCreditPerCustomer creditPerCustomer) {
        this.creditPerCustomer = creditPerCustomer;
    }

    @Override
    public Money getUsableCredit(UUID customerId, Currency outputCurrency) {
        return creditPerCustomer.getUsableCreditForCustomer(customerId, outputCurrency);
    }
}
