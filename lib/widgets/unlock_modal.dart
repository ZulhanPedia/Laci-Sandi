import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:local_auth/local_auth.dart';

import '../services/vault_db.dart';

Future<bool> showUnlockVerificationDialog(
  BuildContext context, {
  required bool biometricEnabled,
  String reason = 'Verifikasi 1x untuk melihat atau menyalin password.',
}) async {
  final localAuth = LocalAuthentication();

  if (biometricEnabled) {
    try {
      final canCheck = await localAuth.canCheckBiometrics ||
          await localAuth.isDeviceSupported();
      if (canCheck) {
        final didAuth = await localAuth.authenticate(
          localizedReason: reason,
          options: const AuthenticationOptions(
            biometricOnly: false,
            stickyAuth: true,
          ),
        );
        if (didAuth) return true;
      }
    } on PlatformException {
      // Fallback ke modal PIN aplikasi jika biometrik gagal/dibatalkan
    }
  }

  if (!context.mounted) return false;
  final result = await showModalBottomSheet<bool>(
    context: context,
    isScrollControlled: true,
    backgroundColor: Colors.transparent,
    builder: (ctx) => _PinFallbackSheet(reason: reason),
  );
  return result ?? false;
}

class _PinFallbackSheet extends StatefulWidget {
  final String reason;

  const _PinFallbackSheet({required this.reason});

  @override
  State<_PinFallbackSheet> createState() => _PinFallbackSheetState();
}

class _PinFallbackSheetState extends State<_PinFallbackSheet> {
  String _pin = '';
  String? _error;
  bool _checking = false;

  Future<void> _onDigit(String d) async {
    if (_pin.length >= 6 || _checking) return;
    setState(() {
      _pin += d;
      _error = null;
    });

    if (_pin.length == 6) {
      setState(() => _checking = true);
      final ok = await VaultDb.instance.verifyPin(_pin);
      if (!mounted) return;
      if (ok) {
        Navigator.of(context).pop(true);
      } else {
        setState(() {
          _checking = false;
          _pin = '';
          _error = 'PIN tidak sesuai. Silakan coba lagi.';
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    return Container(
      decoration: BoxDecoration(
        color: isDark ? const Color(0xFF18181B) : Colors.white,
        borderRadius: const BorderRadius.vertical(top: Radius.circular(24)),
      ),
      padding: EdgeInsets.fromLTRB(
        24,
        16,
        24,
        24 + MediaQuery.of(context).viewInsets.bottom,
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Container(
            width: 40,
            height: 4,
            decoration: BoxDecoration(
              color: Colors.grey.withValues(alpha: 0.4),
              borderRadius: BorderRadius.circular(4),
            ),
          ),
          const SizedBox(height: 16),
          const Text(
            'Verifikasi PIN Aplikasi',
            style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700),
          ),
          const SizedBox(height: 6),
          Text(
            widget.reason,
            textAlign: TextAlign.center,
            style: TextStyle(
              fontSize: 12,
              color: isDark ? Colors.grey[400] : Colors.grey[600],
            ),
          ),
          const SizedBox(height: 20),
          Row(
            mainAxisAlignment: MainAxisAlignment.center,
            children: List.generate(6, (idx) {
              final filled = idx < _pin.length;
              return Container(
                width: 14,
                height: 14,
                margin: const EdgeInsets.symmetric(horizontal: 7),
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  color: filled ? const Color(0xFF0B4F6C) : Colors.transparent,
                  border: Border.all(
                    color: filled
                        ? const Color(0xFF0B4F6C)
                        : Colors.grey.withValues(alpha: 0.6),
                  ),
                ),
              );
            }),
          ),
          if (_error != null) ...[
            const SizedBox(height: 12),
            Text(
              _error!,
              style: const TextStyle(color: Color(0xFFEF4444), fontSize: 12),
            ),
          ],
          const SizedBox(height: 20),
          SizedBox(
            width: 260,
            child: GridView.count(
              shrinkWrap: true,
              physics: const NeverScrollableScrollPhysics(),
              crossAxisCount: 3,
              mainAxisSpacing: 8,
              crossAxisSpacing: 8,
              childAspectRatio: 1.5,
              children: [
                ...['1', '2', '3', '4', '5', '6', '7', '8', '9'].map(
                  (d) => _PinKey(label: d, onTap: () => _onDigit(d)),
                ),
                const SizedBox.shrink(),
                _PinKey(label: '0', onTap: () => _onDigit('0')),
                TextButton(
                  onPressed: _pin.isEmpty
                      ? null
                      : () => setState(() {
                            _pin = _pin.substring(0, _pin.length - 1);
                            _error = null;
                          }),
                  child: const Text('Hapus'),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _PinKey extends StatelessWidget {
  final String label;
  final VoidCallback onTap;

  const _PinKey({required this.label, required this.onTap});

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    return Material(
      color: isDark ? const Color(0xFF27272A) : const Color(0xFFF4F4F5),
      borderRadius: BorderRadius.circular(12),
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(12),
        child: Center(
          child: Text(
            label,
            style: const TextStyle(fontSize: 18, fontWeight: FontWeight.w600),
          ),
        ),
      ),
    );
  }
}
