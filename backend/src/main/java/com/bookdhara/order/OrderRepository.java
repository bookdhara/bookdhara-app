package com.bookdhara.order;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    List<Order> findByBuyerIdOrderByCreatedAtDesc(Long buyerId);

    List<Order> findBySellerIdOrderByCreatedAtDesc(Long sellerId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findByIdForUpdate(@org.springframework.data.repository.query.Param("id") Long id);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT o FROM Order o WHERE o.razorpayOrderId = :rzpOrderId")
    Optional<Order> findByRazorpayOrderIdForUpdate(@org.springframework.data.repository.query.Param("rzpOrderId") String rzpOrderId);

    Optional<Order> findByRefundId(String refundId);

    List<Order> findByStatusAndCreatedAtBefore(Order.Status status, java.time.Instant before);

    List<Order> findByPayoutStatusOrderByCompletedAtAsc(Order.PayoutStatus status);

    List<Order> findByRefundStatusOrderByUpdatedAtAsc(Order.RefundStatus status);

    boolean existsByBuyerIdAndStatusIn(Long buyerId, java.util.Collection<Order.Status> statuses);

    boolean existsBySellerIdAndStatusIn(Long sellerId, java.util.Collection<Order.Status> statuses);

    List<Order> findBySellerIdAndStatusOrderByCreatedAtDesc(Long sellerId, Order.Status status);

    List<Order> findByBuyerIdAndStatusOrderByCreatedAtDesc(Long buyerId, Order.Status status);

    /** Credits a seller will get once their open orders complete. */
    @Query("""
            SELECT COALESCE(SUM(o.sellerPayoutAmount), 0) FROM Order o
            WHERE o.seller.id = :sellerId AND o.status IN :statuses
              AND o.sellerPayout = com.bookdhara.book.BookEnums.Payout.CREDITS
            """)
    long pendingCreditsFor(@Param("sellerId") Long sellerId, @Param("statuses") Collection<Order.Status> statuses);

    @Query("""
            SELECT COALESCE(SUM(o.sellerPayoutAmount), 0) FROM Order o
            WHERE o.seller.id = :sellerId AND o.status = com.bookdhara.order.Order.Status.COMPLETED
              AND o.sellerPayout = com.bookdhara.book.BookEnums.Payout.CASH
            """)
    long cashEarnedBy(@Param("sellerId") Long sellerId);
}
