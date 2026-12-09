import 'package:flutter/material.dart';

class FinderHeader extends StatefulWidget implements PreferredSizeWidget {
  final bool isUnlocked;
  final VoidCallback onToggleLock;
  final ThemeMode themeMode;
  final ValueChanged<ThemeMode> onChangeTheme;

  const FinderHeader({
    super.key,
    required this.isUnlocked,
    required this.onToggleLock,
    required this.themeMode,
    required this.onChangeTheme,
  });

  @override
  Size get preferredSize => const Size.fromHeight(56);

  @override
  State<FinderHeader> createState() => _FinderHeaderState();
}

class _FinderHeaderState extends State<FinderHeader>
    with SingleTickerProviderStateMixin {
  late final AnimationController _blinkController;

  @override
  void initState() {
    super.initState();
    _blinkController = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 900),
    )..repeat(reverse: true);
  }

  @override
  void dispose() {
    _blinkController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    final statusColor = widget.isUnlocked
        ? const Color(0xFF10B981)
        : const Color(0xFFEF4444);

    return AppBar(
      automaticallyImplyLeading: false,
      elevation: 0,
      scrolledUnderElevation: 0,
      backgroundColor: isDark ? const Color(0xFF18181B) : Colors.white,
      surfaceTintColor: Colors.transparent,
      bottom: PreferredSize(
        preferredSize: const Size.fromHeight(1),
        child: Divider(
          height: 1,
          color: isDark ? const Color(0xFF27272A) : const Color(0xFFE4E4E7),
        ),
      ),
      title: Row(
        children: [
          // 3 warna Finder (merah, kuning, hijau) tanpa nama aplikasi
          Container(
            width: 12,
            height: 12,
            decoration: const BoxDecoration(
              color: Color(0xFFFF5F56),
              shape: BoxShape.circle,
            ),
          ),
          const SizedBox(width: 6),
          Container(
            width: 12,
            height: 12,
            decoration: const BoxDecoration(
              color: Color(0xFFFFBD2E),
              shape: BoxShape.circle,
            ),
          ),
          const SizedBox(width: 6),
          Container(
            width: 12,
            height: 12,
            decoration: const BoxDecoration(
              color: Color(0xFF27C93F),
              shape: BoxShape.circle,
            ),
          ),
        ],
      ),
      actions: [
        IconButton(
          tooltip: 'Ubah tema (Sistem / Terang / Gelap)',
          onPressed: () {
            final next = widget.themeMode == ThemeMode.system
                ? ThemeMode.dark
                : widget.themeMode == ThemeMode.dark
                    ? ThemeMode.light
                    : ThemeMode.system;
            widget.onChangeTheme(next);
          },
          icon: Icon(
            widget.themeMode == ThemeMode.system
                ? Icons.monitor_rounded
                : widget.themeMode == ThemeMode.dark
                    ? Icons.dark_mode_rounded
                    : Icons.light_mode_rounded,
            size: 20,
          ),
        ),
        Padding(
          padding: const EdgeInsets.only(right: 12),
          child: InkWell(
            onTap: widget.onToggleLock,
            borderRadius: BorderRadius.circular(10),
            child: Container(
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 7),
              decoration: BoxDecoration(
                color: statusColor.withValues(alpha: 0.12),
                borderRadius: BorderRadius.circular(10),
                border: Border.all(
                  color: statusColor.withValues(alpha: 0.45),
                ),
              ),
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  FadeTransition(
                    opacity: Tween<double>(begin: 0.3, end: 1.0)
                        .animate(_blinkController),
                    child: Container(
                      width: 9,
                      height: 9,
                      decoration: BoxDecoration(
                        color: statusColor,
                        shape: BoxShape.circle,
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Text(
                    widget.isUnlocked ? 'Unlock' : 'Locked',
                    style: TextStyle(
                      fontSize: 12,
                      fontWeight: FontWeight.w700,
                      color: widget.isUnlocked
                          ? (isDark
                              ? const Color(0xFF6EE7B7)
                              : const Color(0xFF047857))
                          : (isDark
                              ? const Color(0xFFFCA5A5)
                              : const Color(0xFFB91C1C)),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ],
    );
  }
}
