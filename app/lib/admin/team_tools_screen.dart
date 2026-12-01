import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:url_launcher/url_launcher.dart';

import '../api/api_client.dart';
import '../theme.dart';
import 'admin_api.dart';

/// Shows "Team tools" in Profile only for the BookDhara team.
class TeamToolsTile extends StatefulWidget {
  const TeamToolsTile({super.key, required this.api});

  final ApiClient api;

  @override
  State<TeamToolsTile> createState() => _TeamToolsTileState();
}

class _TeamToolsTileState extends State<TeamToolsTile> {
  bool _admin = false;

  @override
  void initState() {
    super.initState();
    AdminApi(widget.api).isAdmin().then((v) {
      if (mounted) setState(() => _admin = v);
    }).catchError((Object _) {});
  }

  @override
  Widget build(BuildContext context) {
    if (!_admin) return const SizedBox.shrink();
    return ListTile(
      leading: const Icon(Icons.admin_panel_settings_outlined),
      title: const Text('Team tools'),
      subtitle: const Text('Payouts to send, refunds to retry'),
      trailing: const Icon(Icons.chevron_right),
      onTap: () => Navigator.of(context).push(MaterialPageRoute<void>(
        builder: (_) => TeamToolsScreen(admin: AdminApi(widget.api)),
      )),
    );
  }
}

class TeamToolsScreen extends StatefulWidget {
  const TeamToolsScreen({super.key, required this.admin});

  final AdminApi admin;

  @override
  State<TeamToolsScreen> createState() => _TeamToolsScreenState();
}

class _TeamToolsScreenState extends State<TeamToolsScreen> {
  List<PayoutItem>? _payouts;
  List<FailedRefund>? _refunds;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final payouts = await widget.admin.payouts();
      final refunds = await widget.admin.failedRefunds();
      if (mounted) {
        setState(() {
          _payouts = payouts;
          _refunds = refunds;
        });
      }
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    }
  }

  void _snack(String text) => ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(text)));

  /// Opens the phone's UPI app with the seller's UPI ID and amount filled in.
  Future<void> _openUpi(PayoutItem p) async {
    final uri = Uri(scheme: 'upi', host: 'pay', queryParameters: {
      'pa': p.sellerUpiId!,
      'pn': p.sellerName ?? 'BookDhara seller',
      'am': '${p.amount}',
      'cu': 'INR',
      'tn': 'BookDhara order ${p.orderId}',
    });
    final opened = await launchUrl(uri, mode: LaunchMode.externalApplication);
    if (!opened) _snack('No UPI app opened. Copy the UPI ID and pay from your UPI app instead.');
  }

  Future<void> _markPaid(PayoutItem p) async {
    final reference = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text('Mark ₹${p.amount} as sent?'),
        content: TextField(
          controller: reference,
          decoration: const InputDecoration(labelText: 'UPI reference (optional)'),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Cancel')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Mark sent')),
        ],
      ),
    );
    final ref = reference.text.trim();
    reference.dispose();
    if (ok != true) return;
    try {
      await widget.admin.markPaid(p.orderId, ref);
      _snack('Marked as sent. The seller sees it in their order.');
      _load();
    } on ApiException catch (e) {
      _snack(e.message);
    }
  }

  Future<void> _retry(FailedRefund r) async {
    try {
      await widget.admin.retryRefund(r.orderId);
      _snack('Refund sent to Razorpay again.');
      _load();
    } on ApiException catch (e) {
      _snack(e.message);
    }
  }

  @override
  Widget build(BuildContext context) {
    final payouts = _payouts;
    final refunds = _refunds;
    return Scaffold(
      appBar: AppBar(title: const Text('Team tools')),
      body: _error != null
          ? Center(child: Text(_error!))
          : payouts == null || refunds == null
              ? const Center(child: CircularProgressIndicator())
              : RefreshIndicator(
                  onRefresh: _load,
                  child: ListView(padding: const EdgeInsets.all(16), children: [
                    Text('Payouts to send', style: Theme.of(context).textTheme.titleMedium),
                    const SizedBox(height: 4),
                    Text('Pay each seller from your UPI app, then tap Mark sent.',
                        style: TextStyle(color: context.pal.muted)),
                    const SizedBox(height: 8),
                    if (payouts.isEmpty) const Padding(padding: EdgeInsets.all(12), child: Text('Nothing to pay right now. 🎉')),
                    for (final p in payouts)
                      Card(
                        child: Padding(
                          padding: const EdgeInsets.all(12),
                          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                            Text('₹${p.amount} to ${p.sellerName ?? 'seller'}',
                                style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 16)),
                            Text('Order #${p.orderId} · ${p.bookTitle}', style: TextStyle(color: context.pal.muted)),
                            const SizedBox(height: 6),
                            p.sellerUpiId == null
                                ? Text('No UPI ID yet. Email ${p.sellerEmail ?? 'the seller'} to add it in Profile.',
                                    style: TextStyle(color: context.pal.danger))
                                : SelectableText('UPI: ${p.sellerUpiId}'),
                            const SizedBox(height: 8),
                            Wrap(spacing: 8, runSpacing: 8, children: [
                              if (p.sellerUpiId != null) ...[
                                OutlinedButton.icon(
                                  onPressed: () async {
                                    await Clipboard.setData(ClipboardData(text: p.sellerUpiId!));
                                    _snack('UPI ID copied.');
                                  },
                                  icon: const Icon(Icons.copy, size: 18),
                                  label: const Text('Copy UPI ID'),
                                ),
                                OutlinedButton.icon(
                                  onPressed: () => _openUpi(p),
                                  icon: const Icon(Icons.open_in_new, size: 18),
                                  label: const Text('Open UPI app'),
                                ),
                              ],
                              FilledButton(onPressed: () => _markPaid(p), child: const Text('Mark sent')),
                            ]),
                          ]),
                        ),
                      ),
                    const SizedBox(height: 24),
                    Text('Refunds that failed', style: Theme.of(context).textTheme.titleMedium),
                    const SizedBox(height: 8),
                    if (refunds.isEmpty) const Padding(padding: EdgeInsets.all(12), child: Text('None.')),
                    for (final r in refunds)
                      Card(
                        child: ListTile(
                          title: Text('₹${r.amount} to ${r.buyerName ?? 'buyer'}'),
                          subtitle: Text('Order #${r.orderId} · ${r.bookTitle}'),
                          trailing: TextButton(onPressed: () => _retry(r), child: const Text('Retry')),
                        ),
                      ),
                  ]),
                ),
    );
  }
}
