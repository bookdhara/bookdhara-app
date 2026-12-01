package com.bookdhara.payment;

import com.bookdhara.order.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Every few minutes: give back books (and credits) held by orders nobody paid for. */
@Configuration
@EnableScheduling
public class UnpaidOrderJob {

    private static final Logger log = LoggerFactory.getLogger(UnpaidOrderJob.class);

    private final OrderService orders;
    private final RazorpayProperties razorpay;

    public UnpaidOrderJob(OrderService orders, RazorpayProperties razorpay) {
        this.orders = orders;
        this.razorpay = razorpay;
    }

    @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT1M")
    public void run() {
        if (!razorpay.enabled()) {
            return;
        }
        try {
            int n = orders.expireUnpaid();
            if (n > 0) {
                log.info("Cancelled {} unpaid order(s)", n);
            }
        } catch (RuntimeException e) {
            log.warn("Unpaid order check failed: {}", e.getMessage());
        }
    }
}
