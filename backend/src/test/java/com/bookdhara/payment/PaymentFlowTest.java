package com.bookdhara.payment;

import com.bookdhara.TestLogin;
import com.bookdhara.notify.EmailNotifier;
import com.bookdhara.order.OrderService;
import com.bookdhara.payment.RazorpayApi.GatewayPayment;
import com.bookdhara.payment.RazorpayApi.GatewayRefund;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "bookdhara.razorpay.key-id=rzp_test_key",
        "bookdhara.razorpay.key-secret=test-key-secret",
        "bookdhara.razorpay.webhook-secret=test-webhook-secret",
        "bookdhara.admin.emails=team@example.com"
})
@AutoConfigureMockMvc
class PaymentFlowTest {

    private static final String BOOK = """
            {"title":"Ikigai","price":200,"condition":"GOOD","city":"Mumbai","pincode":"400053",
             "allowsPickup":true,"allowsShipping":false,"payout":"CASH"}
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private OrderService orderService;

    @MockitoBean
    private RazorpayApi gateway;

    @MockitoBean
    private EmailNotifier notifier;

    private String seller;
    private String buyer;
    private long bookId;

    @BeforeEach
    void setUp() throws Exception {
        for (String t : List.of("wishlist_items", "book_alerts", "reports", "user_blocks", "credit_entries", "orders",
                "book_photos", "books", "otp_codes", "users")) {
            jdbc.update("DELETE FROM " + t);
        }
        seller = TestLogin.login(mvc, json, "riya@example.com", "Riya");
        buyer = TestLogin.login(mvc, json, "aman@example.com", "Aman");
        bookId = read(mvc.perform(post("/api/books").header("Authorization", seller)
                .contentType(MediaType.APPLICATION_JSON).content(BOOK)).andExpect(status().isCreated())).get("id").asLong();
        when(gateway.createOrder(anyLong(), anyString())).thenReturn("order_RZP1");
    }

    @Test
    void buyerPaysOnceAndOnlyThenTheSellerSeesTheOrder() throws Exception {
        // ₹200 book + ₹5 fee = ₹205; payment fee covers 2.36% of the total: ceil(205*236/9764) = 5 -> ₹210.
        mvc.perform(get("/api/orders/quote?bookId=" + bookId + "&method=PICKUP").header("Authorization", buyer))
                .andExpect(jsonPath("$.payOnline").value(true))
                .andExpect(jsonPath("$.paymentFee").value(5))
                .andExpect(jsonPath("$.cashToPay").value(210));

        JsonNode order = read(placeOrder().andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AWAITING_PAYMENT"))
                .andExpect(jsonPath("$.cashPaid").value(210))
                .andExpect(jsonPath("$.payment.keyId").value("rzp_test_key"))
                .andExpect(jsonPath("$.payment.razorpayOrderId").value("order_RZP1"))
                .andExpect(jsonPath("$.payment.amountPaise").value(21000))
                .andExpect(jsonPath("$.handoverCode").doesNotExist())
                .andExpect(jsonPath("$.actions.canPay").value(true)));
        long orderId = order.get("id").asLong();
        verify(gateway).createOrder(21000L, "bookdhara_order_" + orderId);

        // Seller can't see it yet; the book is held.
        mvc.perform(get("/api/orders/" + orderId).header("Authorization", seller)).andExpect(status().isNotFound());
        mvc.perform(get("/api/orders?role=selling").header("Authorization", seller)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/books/" + bookId).header("Authorization", seller)).andExpect(jsonPath("$.status").value("RESERVED"));

        // A forged signature is refused before we even ask Razorpay.
        confirm(orderId, "order_RZP1", "pay_1", "deadbeef").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PAYMENT_INVALID"));
        // A real signature for a different order is refused too.
        confirm(orderId, "order_OTHER", "pay_1", sign("order_OTHER|pay_1")).andExpect(status().isBadRequest());
        verify(gateway, never()).fetchPayment(anyString());

        // Signature fine, but Razorpay says the amount was ₹1: not paid.
        when(gateway.fetchPayment("pay_cheap")).thenReturn(new GatewayPayment("pay_cheap", "order_RZP1", 100, "INR", "captured"));
        confirm(orderId, "order_RZP1", "pay_cheap", sign("order_RZP1|pay_cheap")).andExpect(status().isPaymentRequired());

        // The real payment.
        when(gateway.fetchPayment("pay_1")).thenReturn(new GatewayPayment("pay_1", "order_RZP1", 21000, "INR", "captured"));
        confirm(orderId, "order_RZP1", "pay_1", sign("order_RZP1|pay_1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PLACED"))
                .andExpect(jsonPath("$.paymentMode").value("RAZORPAY"))
                .andExpect(jsonPath("$.handoverCode").isNotEmpty())
                .andExpect(jsonPath("$.payment").doesNotExist());
        // Sending it again is harmless.
        confirm(orderId, "order_RZP1", "pay_1", sign("order_RZP1|pay_1")).andExpect(status().isOk());

        verify(notifier, timeout(3000)).send(eq("riya@example.com"), contains("Your book sold"), anyString(), anyString());
        mvc.perform(get("/api/orders/" + orderId).header("Authorization", seller)).andExpect(status().isOk());
    }

    @Test
    void authorizedPaymentsAreCaptured() throws Exception {
        long orderId = read(placeOrder()).get("id").asLong();
        when(gateway.fetchPayment("pay_2")).thenReturn(new GatewayPayment("pay_2", "order_RZP1", 21000, "INR", "authorized"));
        when(gateway.capture("pay_2", 21000)).thenReturn(new GatewayPayment("pay_2", "order_RZP1", 21000, "INR", "captured"));
        confirm(orderId, "order_RZP1", "pay_2", sign("order_RZP1|pay_2")).andExpect(jsonPath("$.status").value("PLACED"));
        verify(gateway).capture("pay_2", 21000);
    }

    @Test
    void webhookMarksPaidAndRejectsForgeries() throws Exception {
        long orderId = read(placeOrder()).get("id").asLong();
        String body = """
                {"event":"payment.captured","payload":{"payment":{"entity":
                {"id":"pay_3","order_id":"order_RZP1","amount":21000,"currency":"INR","status":"captured"}}}}""";

        webhook(body, "forged").andExpect(status().isUnauthorized());
        webhook(body, null).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/orders/" + orderId).header("Authorization", buyer)).andExpect(jsonPath("$.status").value("AWAITING_PAYMENT"));

        webhook(body, hmac(body, "test-webhook-secret")).andExpect(status().isOk());
        mvc.perform(get("/api/orders/" + orderId).header("Authorization", buyer)).andExpect(jsonPath("$.status").value("PLACED"));
        // Delivered twice by Razorpay: still one paid order.
        webhook(body, hmac(body, "test-webhook-secret")).andExpect(status().isOk());
    }

    @Test
    void cancellingAPaidOrderRefundsTheBuyer() throws Exception {
        long orderId = paidOrder("pay_4");
        when(gateway.refund("pay_4", 21000)).thenReturn(new GatewayRefund("rfnd_1", "pending"));

        mvc.perform(post("/api/orders/" + orderId + "/cancel").header("Authorization", seller)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refundStatus").value("PENDING"));
        verify(gateway).refund("pay_4", 21000);

        String body = """
                {"event":"refund.processed","payload":{"refund":{"entity":{"id":"rfnd_1","payment_id":"pay_4","status":"processed"}}}}""";
        webhook(body, hmac(body, "test-webhook-secret")).andExpect(status().isOk());
        mvc.perform(get("/api/orders/" + orderId).header("Authorization", buyer)).andExpect(jsonPath("$.refundStatus").value("DONE"));
    }

    @Test
    void unpaidOrdersExpireAndLatePaymentsAreRefunded() throws Exception {
        long orderId = read(placeOrder()).get("id").asLong();
        jdbc.update("UPDATE orders SET created_at = created_at - INTERVAL '1' HOUR WHERE id = ?", orderId);
        when(gateway.paymentsOfOrder("order_RZP1")).thenReturn(List.of());

        assertThat(orderService.expireUnpaid()).isEqualTo(1);
        mvc.perform(get("/api/orders/" + orderId).header("Authorization", buyer)).andExpect(jsonPath("$.status").value("CANCELLED"));
        mvc.perform(get("/api/books/" + bookId).header("Authorization", seller)).andExpect(jsonPath("$.status").value("AVAILABLE"));

        // The buyer's payment arrives after we gave up: it's refunded automatically.
        when(gateway.refund("pay_late", 21000)).thenReturn(new GatewayRefund("rfnd_2", "processed"));
        String body = """
                {"event":"payment.captured","payload":{"payment":{"entity":
                {"id":"pay_late","order_id":"order_RZP1","amount":21000,"currency":"INR","status":"captured"}}}}""";
        webhook(body, hmac(body, "test-webhook-secret")).andExpect(status().isOk());
        verify(gateway).refund("pay_late", 21000);
        mvc.perform(get("/api/orders/" + orderId).header("Authorization", buyer)).andExpect(jsonPath("$.refundStatus").value("DONE"));
    }

    @Test
    void expiryChecksRazorpayFirst() throws Exception {
        long orderId = read(placeOrder()).get("id").asLong();
        jdbc.update("UPDATE orders SET created_at = created_at - INTERVAL '1' HOUR WHERE id = ?", orderId);
        when(gateway.paymentsOfOrder("order_RZP1")).thenReturn(
                List.of(new GatewayPayment("pay_5", "order_RZP1", 21000, "INR", "captured")));

        assertThat(orderService.expireUnpaid()).isZero();
        mvc.perform(get("/api/orders/" + orderId).header("Authorization", buyer)).andExpect(jsonPath("$.status").value("PLACED"));
    }

    @Test
    void sellerPayoutsShowUpForTheTeamUntilMarkedPaid() throws Exception {
        String team = TestLogin.login(mvc, json, "team@example.com", "Team");
        mvc.perform(put("/api/me/upi").header("Authorization", seller).contentType(MediaType.APPLICATION_JSON)
                .content("{\"upiId\":\"not a upi\"}")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/me/upi").header("Authorization", seller).contentType(MediaType.APPLICATION_JSON)
                .content("{\"upiId\":\" Riya.K@OkHdfcBank \"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.upiId").value("riya.k@okhdfcbank"));

        long orderId = paidOrder("pay_6");
        String code = read(mvc.perform(get("/api/orders/" + orderId).header("Authorization", buyer))).get("handoverCode").asText();
        mvc.perform(post("/api/orders/" + orderId + "/handover").header("Authorization", seller)
                .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + code + "\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/orders/" + orderId).header("Authorization", seller))
                .andExpect(jsonPath("$.payoutStatus").value("PENDING"));

        mvc.perform(get("/api/admin/payouts").header("Authorization", buyer)).andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/status").header("Authorization", buyer)).andExpect(jsonPath("$.admin").value(false));
        mvc.perform(get("/api/admin/status").header("Authorization", team)).andExpect(jsonPath("$.admin").value(true));
        mvc.perform(get("/api/admin/payouts").header("Authorization", team))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].sellerUpiId").value("riya.k@okhdfcbank"))
                .andExpect(jsonPath("$[0].amount").value(200));

        mvc.perform(post("/api/admin/payouts/" + orderId + "/paid").header("Authorization", team)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reference\":\"UPI 1234\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/admin/payouts").header("Authorization", team)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/orders/" + orderId).header("Authorization", seller)).andExpect(jsonPath("$.payoutStatus").value("PAID"));
        mvc.perform(post("/api/admin/payouts/" + orderId + "/paid").header("Authorization", team)
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isConflict());
    }

    @Test
    void failedRefundsCanBeRetriedByTheTeam() throws Exception {
        String team = TestLogin.login(mvc, json, "team@example.com", "Team");
        long orderId = paidOrder("pay_7");
        when(gateway.refund("pay_7", 21000)).thenThrow(new com.bookdhara.common.ApiException(
                org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_GATEWAY_ERROR", "down"));
        mvc.perform(post("/api/orders/" + orderId + "/cancel").header("Authorization", buyer)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.refundStatus").value("FAILED"));

        mvc.perform(get("/api/admin/refunds/failed").header("Authorization", team)).andExpect(jsonPath("$.length()").value(1));
        org.mockito.Mockito.reset(gateway);
        when(gateway.refund("pay_7", 21000)).thenReturn(new GatewayRefund("rfnd_3", "processed"));
        mvc.perform(post("/api/admin/refunds/" + orderId + "/retry").header("Authorization", team)).andExpect(status().isOk());
        mvc.perform(get("/api/admin/refunds/failed").header("Authorization", team)).andExpect(jsonPath("$.length()").value(0));
    }

    private long paidOrder(String paymentId) throws Exception {
        long orderId = read(placeOrder()).get("id").asLong();
        when(gateway.fetchPayment(paymentId)).thenReturn(new GatewayPayment(paymentId, "order_RZP1", 21000, "INR", "captured"));
        confirm(orderId, "order_RZP1", paymentId, sign("order_RZP1|" + paymentId)).andExpect(status().isOk());
        return orderId;
    }

    private ResultActions placeOrder() throws Exception {
        return mvc.perform(post("/api/orders").header("Authorization", buyer).contentType(MediaType.APPLICATION_JSON)
                .content("{\"bookId\":" + bookId + ",\"method\":\"PICKUP\",\"creditsToUse\":0}"));
    }

    private ResultActions confirm(long orderId, String rzpOrder, String paymentId, String signature) throws Exception {
        return mvc.perform(post("/api/orders/" + orderId + "/payment").header("Authorization", buyer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"razorpayOrderId\":\"" + rzpOrder + "\",\"razorpayPaymentId\":\"" + paymentId
                        + "\",\"razorpaySignature\":\"" + signature + "\"}"));
    }

    private ResultActions webhook(String body, String signature) throws Exception {
        var req = post("/api/payments/razorpay/webhook").contentType(MediaType.APPLICATION_JSON).content(body);
        if (signature != null) {
            req.header("X-Razorpay-Signature", signature);
        }
        return mvc.perform(req);
    }

    private static String sign(String data) throws Exception {
        return hmac(data, "test-key-secret");
    }

    private static String hmac(String data, String secret) throws Exception {
        return RazorpaySignaturesTest.hmac(data, secret);
    }

    private JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
