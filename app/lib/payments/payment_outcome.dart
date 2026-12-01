/// How a Razorpay Checkout attempt ended.
sealed class PaymentOutcome {
  const PaymentOutcome();
}

/// Checkout says it worked. The server still verifies all of this before the order counts as paid.
class PaymentSucceeded extends PaymentOutcome {
  const PaymentSucceeded({required this.paymentId, required this.orderId, required this.signature});

  final String paymentId;
  final String orderId;
  final String signature;
}

class PaymentCancelled extends PaymentOutcome {
  const PaymentCancelled();
}

class PaymentFailed extends PaymentOutcome {
  const PaymentFailed(this.message);

  final String message;
}
