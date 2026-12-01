package com.bookdhara.payment;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * feeBps: the "Payment fee" added at checkout to cover the gateway's cut, in basis points
 * (236 = 2.36%, roughly 2% + 18% GST). 0 means BookDhara absorbs it.
 * unpaidMinutes: how long an order may wait for payment before it is cancelled and the book relisted.
 */
@ConfigurationProperties(prefix = "bookdhara.payments")
public record PaymentProperties(int feeBps, int unpaidMinutes) {

    /** Fee so that, after the gateway takes feeBps of the whole amount, [base] is left. Rounded up to ₹1. */
    public int feeFor(int base) {
        if (base <= 0 || feeBps <= 0) {
            return 0;
        }
        return (int) Math.ceil(base * (double) feeBps / (10_000 - feeBps));
    }
}
