package com.bookdhara.payment;

import com.bookdhara.common.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/** Talks to api.razorpay.com over HTTPS with the key id and secret (Basic auth). */
@Component
public class HttpRazorpayApi implements RazorpayApi {

    private static final Logger log = LoggerFactory.getLogger(HttpRazorpayApi.class);

    private final RazorpayProperties properties;
    private final RestClient client;

    public HttpRazorpayApi(RazorpayProperties properties, RestClient.Builder builder) {
        this.properties = properties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(15_000);
        RestClient.Builder b = builder.clone().baseUrl("https://api.razorpay.com/v1").requestFactory(factory);
        if (properties.enabled()) {
            String auth = Base64.getEncoder().encodeToString(
                    (properties.keyId() + ":" + properties.keySecret()).getBytes(StandardCharsets.UTF_8));
            b = b.defaultHeader(HttpHeaders.AUTHORIZATION, "Basic " + auth);
        }
        this.client = b.build();
    }

    @Override
    public String createOrder(long amountPaise, String receipt) {
        JsonNode r = call(() -> client.post().uri("/orders").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("amount", amountPaise, "currency", "INR", "receipt", receipt))
                .retrieve().body(JsonNode.class));
        return r.path("id").asText();
    }

    @Override
    public GatewayPayment fetchPayment(String paymentId) {
        return payment(call(() -> client.get().uri("/payments/{id}", paymentId).retrieve().body(JsonNode.class)));
    }

    @Override
    public List<GatewayPayment> paymentsOfOrder(String razorpayOrderId) {
        JsonNode r = call(() -> client.get().uri("/orders/{id}/payments", razorpayOrderId).retrieve().body(JsonNode.class));
        List<GatewayPayment> list = new ArrayList<>();
        r.path("items").forEach(p -> list.add(payment(p)));
        return list;
    }

    @Override
    public GatewayPayment capture(String paymentId, long amountPaise) {
        return payment(call(() -> client.post().uri("/payments/{id}/capture", paymentId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("amount", amountPaise, "currency", "INR"))
                .retrieve().body(JsonNode.class)));
    }

    @Override
    public GatewayRefund refund(String paymentId, long amountPaise) {
        JsonNode r = call(() -> client.post().uri("/payments/{id}/refund", paymentId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("amount", amountPaise))
                .retrieve().body(JsonNode.class));
        return new GatewayRefund(r.path("id").asText(), r.path("status").asText());
    }

    private static GatewayPayment payment(JsonNode p) {
        return new GatewayPayment(p.path("id").asText(), p.path("order_id").asText(null), p.path("amount").asLong(),
                p.path("currency").asText(), p.path("status").asText());
    }

    private JsonNode call(java.util.function.Supplier<JsonNode> request) {
        if (!properties.enabled()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENTS_OFF", "Online payment isn't set up yet.");
        }
        try {
            JsonNode body = request.get();
            if (body == null) {
                throw new RestClientException("empty response");
            }
            return body;
        } catch (RestClientException e) {
            // Never log keys; the message from RestClient holds only status and body.
            log.warn("Razorpay call failed: {}", e.getMessage());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_GATEWAY_ERROR",
                    "The payment service didn't respond. Please try again in a minute.");
        }
    }
}
