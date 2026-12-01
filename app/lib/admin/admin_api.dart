import '../api/api_client.dart';

class PayoutItem {
  PayoutItem.fromJson(Map<String, dynamic> j)
      : orderId = (j['orderId'] as num).toInt(),
        bookTitle = j['bookTitle'] as String,
        sellerName = j['sellerName'] as String?,
        sellerEmail = j['sellerEmail'] as String?,
        sellerUpiId = j['sellerUpiId'] as String?,
        amount = (j['amount'] as num).toInt();

  final int orderId;
  final String bookTitle;
  final String? sellerName;
  final String? sellerEmail;
  final String? sellerUpiId;
  final int amount;
}

class FailedRefund {
  FailedRefund.fromJson(Map<String, dynamic> j)
      : orderId = (j['orderId'] as num).toInt(),
        bookTitle = j['bookTitle'] as String,
        buyerName = j['buyerName'] as String?,
        amount = (j['amount'] as num).toInt();

  final int orderId;
  final String bookTitle;
  final String? buyerName;
  final int amount;
}

/// The BookDhara team's tools. The server refuses these for everyone else.
class AdminApi {
  AdminApi(this.api);

  final ApiClient api;

  Future<bool> isAdmin() async => (await api.get('/api/admin/status'))['admin'] == true;

  Future<List<PayoutItem>> payouts() async =>
      (await api.getList('/api/admin/payouts')).map((e) => PayoutItem.fromJson(e as Map<String, dynamic>)).toList();

  Future<void> markPaid(int orderId, String? reference) async =>
      api.post('/api/admin/payouts/$orderId/paid', {if (reference != null && reference.isNotEmpty) 'reference': reference});

  Future<List<FailedRefund>> failedRefunds() async => (await api.getList('/api/admin/refunds/failed'))
      .map((e) => FailedRefund.fromJson(e as Map<String, dynamic>))
      .toList();

  Future<void> retryRefund(int orderId) async => api.post('/api/admin/refunds/$orderId/retry', {});
}
