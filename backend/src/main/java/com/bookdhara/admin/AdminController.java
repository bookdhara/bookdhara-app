package com.bookdhara.admin;

import com.bookdhara.common.ApiException;
import com.bookdhara.order.Order;
import com.bookdhara.order.OrderRepository;
import com.bookdhara.order.OrderService;
import com.bookdhara.safety.AdminProperties;
import com.bookdhara.user.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** The BookDhara team's tools: seller payouts to send, and refunds that need another try. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    public record PayoutItem(Long orderId, String bookTitle, Long sellerId, String sellerName, String sellerEmail,
                             String sellerUpiId, int amount, Instant completedAt) {
    }

    public record RefundItem(Long orderId, String bookTitle, String buyerName, int amount, String razorpayPaymentId,
                             Instant updatedAt) {
    }

    public record MarkPaidRequest(@Size(max = 60) String reference) {
    }

    private final AdminProperties admins;
    private final UserRepository users;
    private final OrderRepository orders;
    private final OrderService orderService;

    public AdminController(AdminProperties admins, UserRepository users, OrderRepository orders, OrderService orderService) {
        this.admins = admins;
        this.users = users;
        this.orders = orders;
        this.orderService = orderService;
    }

    /** Lets the app decide whether to show the team's screens. */
    @GetMapping("/status")
    public Map<String, Boolean> status(@AuthenticationPrincipal Long userId) {
        return Map.of("admin", isAdmin(userId));
    }

    @GetMapping("/payouts")
    @Transactional(readOnly = true)
    public List<PayoutItem> payouts(@AuthenticationPrincipal Long userId) {
        requireAdmin(userId);
        return orders.findByPayoutStatusOrderByCompletedAtAsc(Order.PayoutStatus.PENDING).stream()
                .map(o -> new PayoutItem(o.getId(), o.getBook().getTitle(), o.getSeller().getId(), o.getSeller().getName(),
                        o.getSeller().getEmail(), o.getSeller().getUpiId(), o.getSellerPayoutAmount(), o.getCompletedAt()))
                .toList();
    }

    @PostMapping("/payouts/{orderId}/paid")
    public void markPaid(@AuthenticationPrincipal Long userId, @PathVariable Long orderId,
                         @Valid @RequestBody(required = false) MarkPaidRequest r) {
        requireAdmin(userId);
        orderService.markPayoutSent(orderId, r == null ? null : r.reference());
    }

    @GetMapping("/refunds/failed")
    @Transactional(readOnly = true)
    public List<RefundItem> failedRefunds(@AuthenticationPrincipal Long userId) {
        requireAdmin(userId);
        return orders.findByRefundStatusOrderByUpdatedAtAsc(Order.RefundStatus.FAILED).stream()
                .map(o -> new RefundItem(o.getId(), o.getBook().getTitle(), o.getBuyer().getName(), o.getCashPaid(),
                        o.getRazorpayPaymentId(), o.getUpdatedAt()))
                .toList();
    }

    @PostMapping("/refunds/{orderId}/retry")
    public void retryRefund(@AuthenticationPrincipal Long userId, @PathVariable Long orderId) {
        requireAdmin(userId);
        orderService.retryRefund(orderId);
    }

    private boolean isAdmin(Long userId) {
        return users.findById(userId).map(u -> admins.isAdmin(u.getEmail())).orElse(false);
    }

    private void requireAdmin(Long userId) {
        if (!isAdmin(userId)) {
            // Same answer as a missing page, so outsiders can't even tell these tools exist.
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Not found");
        }
    }
}
