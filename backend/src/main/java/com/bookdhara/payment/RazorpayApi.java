package com.bookdhara.payment;

import java.util.List;

/** The few Razorpay calls we make. Amounts are in paise (₹1 = 100). */
public interface RazorpayApi {

    record GatewayPayment(String id, String orderId, long amountPaise, String currency, String status) {
        public boolean captured() { return "captured".equals(status); }
        public boolean authorized() { return "authorized".equals(status); }
    }

    record GatewayRefund(String id, String status) {
    }

    /** Creates a Razorpay order and returns its id (order_…). */
    String createOrder(long amountPaise, String receipt);

    GatewayPayment fetchPayment(String paymentId);

    List<GatewayPayment> paymentsOfOrder(String razorpayOrderId);

    GatewayPayment capture(String paymentId, long amountPaise);

    GatewayRefund refund(String paymentId, long amountPaise);
}
