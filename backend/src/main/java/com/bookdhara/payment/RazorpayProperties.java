package com.bookdhara.payment;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Razorpay keys. The key id is public; the key secret and webhook secret are passwords and live only
 * in Render's environment. Online payment is off until both keys are set.
 */
@ConfigurationProperties(prefix = "bookdhara.razorpay")
public record RazorpayProperties(String keyId, String keySecret, String webhookSecret) {

    public boolean enabled() {
        return keyId != null && !keyId.isBlank() && keySecret != null && !keySecret.isBlank();
    }

    public boolean webhookEnabled() {
        return webhookSecret != null && !webhookSecret.isBlank();
    }
}
