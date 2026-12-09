import 'package:flutter/material.dart';

import 'screens/home_screen.dart';
import 'screens/initial_lock_setup_screen.dart';
import 'services/vault_db.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const LaciSandiApp());
}

class LaciSandiApp extends StatefulWidget {
  const LaciSandiApp({super.key});

  @override
  State<LaciSandiApp> createState() => _LaciSandiAppState();
}

class _LaciSandiAppState extends State<LaciSandiApp> {
  ThemeMode _themeMode = ThemeMode.system;
  bool _loading = true;
  bool _isConfigured = false;
  bool _biometricEnabled = true;

  @override
  void initState() {
    super.initState();
    _loadSecurity();
  }

  Future<void> _loadSecurity() async {
    final settings = await VaultDb.instance.getSecuritySettings();
    if (!mounted) return;
    setState(() {
      _isConfigured = settings.isConfigured;
      _biometricEnabled = settings.biometricEnabled;
      _loading = false;
    });
  }

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'LaciSandi',
      debugShowCheckedModeBanner: false,
      themeMode: _themeMode,
      theme: ThemeData(
        useMaterial3: true,
        brightness: Brightness.light,
        colorSchemeSeed: const Color(0xFF0B4F6C),
        scaffoldBackgroundColor: const Color(0xFFF3F4F6),
      ),
      darkTheme: ThemeData(
        useMaterial3: true,
        brightness: Brightness.dark,
        colorSchemeSeed: const Color(0xFF0B4F6C),
        scaffoldBackgroundColor: const Color(0xFF111215),
      ),
      home: _loading
          ? const Scaffold(
              body: Center(child: CircularProgressIndicator()),
            )
          : !_isConfigured
              ? InitialLockSetupScreen(
                  onSetupComplete: (bioEnabled) {
                    setState(() {
                      _isConfigured = true;
                      _biometricEnabled = bioEnabled;
                    });
                  },
                )
              : HomeScreen(
                  biometricEnabled: _biometricEnabled,
                  themeMode: _themeMode,
                  onChangeTheme: (mode) => setState(() => _themeMode = mode),
                ),
    );
  }
}
