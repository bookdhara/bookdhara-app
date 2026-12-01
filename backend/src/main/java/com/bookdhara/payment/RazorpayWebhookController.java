package com.bookdhara.payment;

import com.bookdhara.order.OrderService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Razorpay tells us about payments here, server to server, so an order is marked paid even if the
 * buyer closes the app right after paying. Anything without a valid signature is rejected.
 */
@RestController
public class RazorpayWebhookController {

    private static final Logger log = LoggerFactory.getLogger(RazorpayWebhookController.class);

    private final RazorpayProperties properties;
    private final OrderService orders;
    private final ObjectMapper json;

    public RazorpayWebhookController(RazorpayProperties properties, OrderService orders, ObjectMapper json) {
        this.properties = properties;
        this.orders = orders;
        this.json = json;
    }

    @PostMapping("/api/payments/razorpay/webhook")
    public ResponseEntity<Void> receive(@RequestBody String rawBody,
                                        @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature) {
        if (!properties.webhookEnabled() || !RazorpaySignatures.webhookValid(rawBody, signature, properties.webhookSecret())) {
            return ResponseEntity.status(401).build();
        }
        try {
            JsonNode event = json.readTree(rawBody);
            String type = event.path("event").asText();
            switch (type) {
                case "payment.captured" -> {
                    JsonNode p = event.path("payload").path("payment").path("entity");
                    orders.onPaymentCaptured(new RazorpayApi.GatewayPayment(p.path("id").asText(),
                            p.path("order_id").asText(null), p.path("amount").asLong(), p.path("currency").asText(),
                            p.path("status").asText()));
                }
                case "refund.processed" -> orders.onRefundProcessed(
                        event.path("payload").path("refund").path("entity").path("id").asText());
                default -> {
                    // payment.failed and others need no action: the order stays unpaid and expires.
                }
            }
        } catch (Exception e) {
            // Tell Razorpay to retry later rather than lose the event.
            log.warn("Could not handle Razorpay webhook: {}", e.getMessage());
            return ResponseEntity.status(500).build();
        }
        return ResponseEntity.ok().build();
    }
}
