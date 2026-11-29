package com.example.ev_station.model.request;

import java.math.BigDecimal;

/**
 * Represents a simulated advance payment request.
 */
public class PaymentRequest {

    private final BigDecimal amount;

    public PaymentRequest(BigDecimal amount) {
        this.amount = amount;
    }

    public BigDecimal getAmount() {
        return amount;
    }
}