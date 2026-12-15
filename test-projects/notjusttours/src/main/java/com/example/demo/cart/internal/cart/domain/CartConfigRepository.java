package com.example.demo.cart.internal.cart.domain;

public interface CartConfigRepository {

    CartConfig findActiveOrDefault();

     CartConfig save(CartConfig cartConfig);

}
