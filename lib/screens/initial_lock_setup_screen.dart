import 'package:flutter/material.dart';

import '../services/vault_db.dart';

class InitialLockSetupScreen extends StatefulWidget {
  final ValueChanged<bool> onSetupComplete;

  const InitialLockSetupScreen({
    super.key,
    required this.onSetupComplete,
  });

  @override
  State<InitialLockSetupScreen> createState() => _InitialLockSetupScreenState();
}

class _InitialLockSetupScreenState extends State<InitialLockSetupScreen> {
  final _pinCtrl = TextEditingController();
  final _confirmCtrl = TextEditingController();
  bool _biometricEnabled = true;
  bool _saving = false;
  String? _error;

  @override
  void dispose() {
    _pinCtrl.dispose();
    _confirmCtrl.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    final pin = _pinCtrl.text.trim();
    final confirm = _confirmCtrl.text.trim();

    if (!RegExp(r'^\d{6}$').hasMatch(pin)) {
      setState(() => _error = 'PIN harus terdiri dari 6 digit angka.');
      return;
    }
    if (pin != confirm) {
      setState(() => _error = 'Konfirmasi PIN tidak cocok.');
      return;
    }

    setState(() {
      _saving = true;
      _error = null;
    });

    await VaultDb.instance.saveInitialSecurity(
      pin: pin,
      biometricEnabled: _biometricEnabled,
    );

    if (!mounted) return;
    widget.onSetupComplete(_biometricEnabled);
  }

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    return Scaffold(
      appBar: AppBar(
        elevation: 0,
        scrolledUnderElevation: 0,
        backgroundColor: isDark ? const Color(0xFF18181B) : Colors.white,
        title: const Row(
          children: [
            CircleAvatar(radius: 6, backgroundColor: Color(0xFFFF5F56)),
            SizedBox(width: 6),
            CircleAvatar(radius: 6, backgroundColor: Color(0xFFFFBD2E)),
            SizedBox(width: 6),
            CircleAvatar(radius: 6, backgroundColor: Color(0xFF27C93F)),
          ],
        ),
        actions: const [
          Padding(
            padding: EdgeInsets.only(right: 16),
            child: Center(
              child: Text(
                'Locked',
                style: TextStyle(
                  color: Color(0xFFEF4444),
                  fontWeight: FontWeight.w700,
                  fontSize: 12,
                ),
              ),
            ),
          ),
        ],
      ),
      body: Center(
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(20),
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 420),
            child: Container(
              padding: const EdgeInsets.all(24),
              decoration: BoxDecoration(
                color: isDark ? const Color(0xFF18181B) : Colors.white,
                borderRadius: BorderRadius.circular(24),
                border: Border.all(
                  color: isDark
                      ? const Color(0xFF27272A)
                      : const Color(0xFFE4E4E7),
                ),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                mainAxisSize: MainAxisSize.min,
                children: [
                  Row(
                    children: [
                      Container(
                        width: 44,
                        height: 44,
                        decoration: BoxDecoration(
                          color: const Color(0xFF0B4F6C).withValues(alpha: 0.14),
                          borderRadius: BorderRadius.circular(14),
                        ),
                        child: const Icon(
                          Icons.verified_user_outlined,
                          color: Color(0xFF0B4F6C),
                        ),
                      ),
                      const SizedBox(width: 12),
                      const Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              'Atur Kunci Keamanan Awal',
                              style: TextStyle(
                                fontSize: 17,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                            SizedBox(height: 2),
                            Text(
                              'Buat PIN 6 digit & aktifkan sidik jari sebelum masuk ke Beranda.',
                              style: TextStyle(fontSize: 12, color: Colors.grey),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 20),
                  if (_error != null) ...[
                    Text(
                      _error!,
                      style: const TextStyle(
                        color: Color(0xFFEF4444),
                        fontSize: 12,
                      ),
                    ),
                    const SizedBox(height: 12),
                  ],
                  TextField(
                    controller: _pinCtrl,
                    obscureText: true,
                    keyboardType: TextInputType.number,
                    maxLength: 6,
                    decoration: const InputDecoration(
                      labelText: 'Buat PIN 6 Digit',
                      prefixIcon: Icon(Icons.key_outlined),
                      border: OutlineInputBorder(),
                      counterText: '',
                    ),
                  ),
                  const SizedBox(height: 12),
                  TextField(
                    controller: _confirmCtrl,
                    obscureText: true,
                    keyboardType: TextInputType.number,
                    maxLength: 6,
                    decoration: const InputDecoration(
                      labelText: 'Ulangi PIN 6 Digit',
                      prefixIcon: Icon(Icons.key_outlined),
                      border: OutlineInputBorder(),
                      counterText: '',
                    ),
                  ),
                  const SizedBox(height: 14),
                  SwitchListTile.adaptive(
                    contentPadding: EdgeInsets.zero,
                    title: const Text(
                      'Aktifkan Sidik Jari HP',
                      style: TextStyle(fontSize: 14, fontWeight: FontWeight.w600),
                    ),
                    subtitle: const Text(
                      'Gunakan sensor biometrik perangkat untuk membuka password',
                      style: TextStyle(fontSize: 12),
                    ),
                    value: _biometricEnabled,
                    onChanged: (v) => setState(() => _biometricEnabled = v),
                  ),
                  const SizedBox(height: 16),
                  FilledButton(
                    style: FilledButton.styleFrom(
                      backgroundColor: const Color(0xFF0B4F6C),
                      minimumSize: const Size.fromHeight(48),
                    ),
                    onPressed: _saving ? null : _submit,
                    child: Text(
                      _saving
                          ? 'Menyiapkan Brankas...'
                          : 'Simpan Kunci & Masuk ke Beranda',
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
