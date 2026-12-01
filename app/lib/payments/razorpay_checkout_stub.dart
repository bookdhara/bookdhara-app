import '../orders/order_models.dart';
import 'payment_outcome.dart';

export 'payment_outcome.dart';

/// Not available on this platform yet.
Future<PaymentOutcome> openRazorpayCheckout(PaymentInfo info) async =>
    const PaymentFailed('Online payment is available on the web app for now.');
