package com.bookdhara.payment;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;

class RazorpaySignaturesTest {

    @Test
    void checkoutSignatureMustMatchOrderAndPayment() throws Exception {
        String sig = hmac("order_ABC|pay_XYZ", "secret");
        assertThat(RazorpaySignatures.checkoutValid("order_ABC", "pay_XYZ", sig, "secret")).isTrue();
        assertThat(RazorpaySignatures.checkoutValid("order_ABC", "pay_XYZ", sig.toUpperCase(), "secret")).isTrue();
        assertThat(RazorpaySignatures.checkoutValid("order_ABC", "pay_OTHER", sig, "secret")).isFalse();
        assertThat(RazorpaySignatures.checkoutValid("order_OTHER", "pay_XYZ", sig, "secret")).isFalse();
        assertThat(RazorpaySignatures.checkoutValid("order_ABC", "pay_XYZ", sig, "wrong-secret")).isFalse();
        assertThat(RazorpaySignatures.checkoutValid("order_ABC", "pay_XYZ", "", "secret")).isFalse();
        assertThat(RazorpaySignatures.checkoutValid("order_ABC", "pay_XYZ", null, "secret")).isFalse();
    }

    @Test
    void webhookSignatureCoversTheExactBody() throws Exception {
        String body = "{\"event\":\"payment.captured\"}";
        String sig = hmac(body, "whsec");
        assertThat(RazorpaySignatures.webhookValid(body, sig, "whsec")).isTrue();
        assertThat(RazorpaySignatures.webhookValid(body + " ", sig, "whsec")).isFalse();
        assertThat(RazorpaySignatures.webhookValid(body, sig, "")).isFalse();
    }

    static String hmac(String data, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    }
}
