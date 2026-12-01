package com.bookdhara.payment;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Razorpay signs what it tells us with HMAC-SHA256. We recompute the signature with our secret and
 * compare in constant time, so a browser or attacker can't fake "payment successful".
 */
public final class RazorpaySignatures {

    private RazorpaySignatures() {
    }

    /** Checkout success: signature over "order_id|payment_id" with the key secret. */
    public static boolean checkoutValid(String orderId, String paymentId, String signature, String keySecret) {
        if (orderId == null || paymentId == null || signature == null || keySecret == null) {
            return false;
        }
        return matches(hmacHex(orderId + "|" + paymentId, keySecret), signature);
    }

    /** Webhook: signature over the exact raw request body with the webhook secret. */
    public static boolean webhookValid(String rawBody, String signature, String webhookSecret) {
        if (rawBody == null || signature == null || webhookSecret == null || webhookSecret.isBlank()) {
            return false;
        }
        return matches(hmacHex(rawBody, webhookSecret), signature);
    }

    static String hmacHex(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 not available", e);
        }
    }

    private static boolean matches(String expectedHex, String givenHex) {
        return MessageDigest.isEqual(expectedHex.getBytes(StandardCharsets.UTF_8),
                givenHex.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
    }
}
