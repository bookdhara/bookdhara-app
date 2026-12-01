import 'dart:async';
import 'dart:js_interop';

import '../orders/order_models.dart';
import 'payment_outcome.dart';

export 'payment_outcome.dart';

/// Defined in web/index.html: opens Razorpay's own payment window.
@JS('bookdharaPay.open')
external void _open(String keyId, String orderId, int amountPaise, String name, String email, String description,
    JSFunction onSuccess, JSFunction onDismiss, JSFunction onFail);

/// Opens Razorpay Checkout. Card and UPI details are typed into Razorpay's window, never into our app.
Future<PaymentOutcome> openRazorpayCheckout(PaymentInfo info) {
  final done = Completer<PaymentOutcome>();
  void finish(PaymentOutcome o) {
    if (!done.isCompleted) done.complete(o);
  }

  try {
    _open(
      info.keyId,
      info.razorpayOrderId,
      info.amountPaise,
      info.buyerName ?? '',
      info.buyerEmail ?? '',
      info.description ?? 'BookDhara order',
      ((String paymentId, String orderId, String signature) =>
          finish(PaymentSucceeded(paymentId: paymentId, orderId: orderId, signature: signature))).toJS,
      (() => finish(const PaymentCancelled())).toJS,
      ((String message) => finish(PaymentFailed(message))).toJS,
    );
  } catch (_) {
    finish(const PaymentFailed("Couldn't open the payment window. Check your connection and try again."));
  }
  return done.future;
}
