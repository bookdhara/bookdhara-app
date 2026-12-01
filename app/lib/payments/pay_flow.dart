import 'package:flutter/material.dart';

import '../api/api_client.dart';
import '../orders/order_models.dart';
import '../orders/orders_api.dart';
import 'razorpay_checkout.dart';

/// Opens Razorpay for an order waiting for payment, then has the server verify the result.
/// Returns the updated order, or null if the buyer closed the window or it didn't go through.
Future<OrderView?> payForOrder(BuildContext context, OrdersApi orders, OrderView order) async {
  final messenger = ScaffoldMessenger.of(context);
  var info = order.payment;
  try {
    info ??= (await orders.pay(order.id)).payment;
  } on ApiException catch (e) {
    messenger.showSnackBar(SnackBar(content: Text(e.message)));
    return null;
  }
  if (info == null) return null;

  final outcome = await openRazorpayCheckout(info);
  switch (outcome) {
    case PaymentSucceeded(:final paymentId, :final orderId, :final signature):
      try {
        return await orders.confirmPayment(order.id, orderId: orderId, paymentId: paymentId, signature: signature);
      } on ApiException catch (e) {
        messenger.showSnackBar(SnackBar(content: Text(e.message)));
        return null;
      }
    case PaymentCancelled():
      messenger.showSnackBar(const SnackBar(
        content: Text("Payment not finished. The book is held for you for 20 minutes. Tap Pay to try again."),
      ));
      return null;
    case PaymentFailed(:final message):
      messenger.showSnackBar(SnackBar(content: Text("$message You haven't been charged. Tap Pay to try again.")));
      return null;
  }
}
