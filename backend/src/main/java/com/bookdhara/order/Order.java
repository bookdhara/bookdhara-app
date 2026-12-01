package com.bookdhara.order;

import com.bookdhara.book.Book;
import com.bookdhara.book.BookEnums.Payout;
import com.bookdhara.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "orders")
public class Order {

    public enum DeliveryMethod { PICKUP, SHIPPING }

    /**
     * AWAITING_PAYMENT (online payment not done yet) -> PLACED -> (SHIPPED, delivery only) -> COMPLETED,
     * or CANCELLED before completion.
     */
    public enum Status { AWAITING_PAYMENT, PLACED, SHIPPED, COMPLETED, CANCELLED }

    /** TEST: no real money (gateway not set up, or nothing to pay). RAZORPAY: paid online. */
    public enum PaymentMode { TEST, RAZORPAY }

    public enum RefundStatus { PENDING, DONE, FAILED }

    /** Cash owed to the seller after a paid order completes; the team pays it by UPI and marks it PAID. */
    public enum PayoutStatus { NONE, PENDING, PAID }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id")
    private Book book;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "buyer_id")
    private User buyer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seller_id")
    private User seller;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_method", nullable = false, length = 10)
    private DeliveryMethod deliveryMethod;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "book_price", nullable = false)
    private int bookPrice;

    @Column(name = "credits_used", nullable = false)
    private int creditsUsed;

    @Column(name = "shipping_fee", nullable = false)
    private int shippingFee;

    @Column(name = "platform_fee", nullable = false)
    private int platformFee;

    @Column(name = "cash_paid", nullable = false)
    private int cashPaid;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_mode", nullable = false, length = 10)
    private PaymentMode paymentMode;

    @Enumerated(EnumType.STRING)
    @Column(name = "seller_payout", nullable = false, length = 10)
    private Payout sellerPayout;

    @Column(name = "seller_payout_amount", nullable = false)
    private int sellerPayoutAmount;

    @Column(name = "handover_code", length = 4)
    private String handoverCode;

    @Column(name = "ship_name", length = 80)
    private String shipName;

    @Column(name = "ship_phone", length = 13)
    private String shipPhone;

    @Column(name = "ship_address", length = 300)
    private String shipAddress;

    @Column(name = "ship_city", length = 60)
    private String shipCity;

    @Column(name = "ship_pincode", length = 6)
    private String shipPincode;

    @Column(name = "tracking_note", length = 200)
    private String trackingNote;

    @Column(name = "cancel_reason", length = 200)
    private String cancelReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "payment_fee", nullable = false)
    private int paymentFee;

    @Column(name = "razorpay_order_id", length = 40)
    private String razorpayOrderId;

    @Column(name = "razorpay_payment_id", length = 40)
    private String razorpayPaymentId;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "refund_id", length = 40)
    private String refundId;

    @Enumerated(EnumType.STRING)
    @Column(name = "refund_status", length = 10)
    private RefundStatus refundStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "payout_status", nullable = false, length = 10)
    private PayoutStatus payoutStatus = PayoutStatus.NONE;

    @Column(name = "payout_paid_at")
    private Instant payoutPaidAt;

    @Column(name = "payout_reference", length = 60)
    private String payoutReference;

    @Column(name = "buyer_read_upto", nullable = false)
    private long buyerReadUpto;

    @Column(name = "seller_read_upto", nullable = false)
    private long sellerReadUpto;

    @Column(name = "buyer_chat_emailed_at")
    private Instant buyerChatEmailedAt;

    @Column(name = "seller_chat_emailed_at")
    private Instant sellerChatEmailedAt;

    protected Order() {
        // for JPA
    }

    Order(Book book, User buyer, DeliveryMethod method, int creditsUsed, int shippingFee, int platformFee,
          int paymentFee, boolean payOnline, Payout sellerPayout, int sellerPayoutAmount, String handoverCode, Instant now) {
        this.book = book;
        this.buyer = buyer;
        this.seller = book.getSeller();
        this.deliveryMethod = method;
        this.status = payOnline ? Status.AWAITING_PAYMENT : Status.PLACED;
        this.bookPrice = book.getPrice();
        this.creditsUsed = creditsUsed;
        this.shippingFee = shippingFee;
        this.platformFee = platformFee;
        this.paymentFee = paymentFee;
        this.cashPaid = bookPrice - creditsUsed + shippingFee + platformFee + paymentFee;
        this.paymentMode = payOnline ? PaymentMode.RAZORPAY : PaymentMode.TEST;
        this.sellerPayout = sellerPayout;
        this.sellerPayoutAmount = sellerPayoutAmount;
        this.handoverCode = handoverCode;
        this.createdAt = now;
        this.updatedAt = now;
    }

    void shipTo(String name, String phone, String address, String city, String pincode) {
        this.shipName = name;
        this.shipPhone = phone;
        this.shipAddress = address;
        this.shipCity = city;
        this.shipPincode = pincode;
    }

    void markShipped(String note, Instant now) {
        this.status = Status.SHIPPED;
        this.trackingNote = note;
        this.updatedAt = now;
    }

    void complete(Instant now) {
        this.status = Status.COMPLETED;
        this.completedAt = now;
        this.updatedAt = now;
        if (paymentMode == PaymentMode.RAZORPAY && sellerPayout == Payout.CASH) {
            this.payoutStatus = PayoutStatus.PENDING;
        }
    }

    void attachGatewayOrder(String razorpayOrderId) {
        this.razorpayOrderId = razorpayOrderId;
    }

    void markPaid(String razorpayPaymentId, Instant now) {
        this.status = Status.PLACED;
        this.razorpayPaymentId = razorpayPaymentId;
        this.paidAt = now;
        this.updatedAt = now;
    }

    /** A paid order (or a late payment on a cancelled one) is being refunded. */
    void refundStarted(String paymentId, String refundId, RefundStatus status, Instant now) {
        if (this.razorpayPaymentId == null) {
            this.razorpayPaymentId = paymentId;
        }
        this.refundId = refundId;
        this.refundStatus = status;
        this.updatedAt = now;
    }

    void refundFinished(Instant now) {
        this.refundStatus = RefundStatus.DONE;
        this.updatedAt = now;
    }

    void payoutSent(String reference, Instant now) {
        this.payoutStatus = PayoutStatus.PAID;
        this.payoutReference = reference;
        this.payoutPaidAt = now;
        this.updatedAt = now;
    }

    void cancel(String reason, Instant now) {
        this.status = Status.CANCELLED;
        this.cancelReason = reason;
        this.updatedAt = now;
    }

    public boolean isOpen() {
        return status == Status.PLACED || status == Status.SHIPPED;
    }

    public boolean isBuyer(Long userId) { return buyer.getId().equals(userId); }

    /** Id of the last chat message this person has seen. */
    public long readUptoFor(Long userId) { return isBuyer(userId) ? buyerReadUpto : sellerReadUpto; }

    public void markReadUpto(Long userId, long messageId) {
        if (isBuyer(userId)) {
            buyerReadUpto = Math.max(buyerReadUpto, messageId);
        } else {
            sellerReadUpto = Math.max(sellerReadUpto, messageId);
        }
    }

    public Instant chatEmailedAtFor(Long userId) { return isBuyer(userId) ? buyerChatEmailedAt : sellerChatEmailedAt; }

    public void markChatEmailed(Long userId, Instant at) {
        if (isBuyer(userId)) {
            buyerChatEmailedAt = at;
        } else {
            sellerChatEmailedAt = at;
        }
    }

    public Long getId() { return id; }
    public Book getBook() { return book; }
    public User getBuyer() { return buyer; }
    public User getSeller() { return seller; }
    public DeliveryMethod getDeliveryMethod() { return deliveryMethod; }
    public Status getStatus() { return status; }
    public int getBookPrice() { return bookPrice; }
    public int getCreditsUsed() { return creditsUsed; }
    public int getShippingFee() { return shippingFee; }
    public int getPlatformFee() { return platformFee; }
    public int getCashPaid() { return cashPaid; }
    public PaymentMode getPaymentMode() { return paymentMode; }
    public Payout getSellerPayout() { return sellerPayout; }
    public int getSellerPayoutAmount() { return sellerPayoutAmount; }
    public String getHandoverCode() { return handoverCode; }
    public String getShipName() { return shipName; }
    public String getShipPhone() { return shipPhone; }
    public String getShipAddress() { return shipAddress; }
    public String getShipCity() { return shipCity; }
    public String getShipPincode() { return shipPincode; }
    public String getTrackingNote() { return trackingNote; }
    public String getCancelReason() { return cancelReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public int getPaymentFee() { return paymentFee; }
    public String getRazorpayOrderId() { return razorpayOrderId; }
    public String getRazorpayPaymentId() { return razorpayPaymentId; }
    public Instant getPaidAt() { return paidAt; }
    public String getRefundId() { return refundId; }
    public RefundStatus getRefundStatus() { return refundStatus; }
    public PayoutStatus getPayoutStatus() { return payoutStatus; }
    public Instant getPayoutPaidAt() { return payoutPaidAt; }
    public String getPayoutReference() { return payoutReference; }
    public boolean isPaidOnline() { return paymentMode == PaymentMode.RAZORPAY && razorpayPaymentId != null; }
}
