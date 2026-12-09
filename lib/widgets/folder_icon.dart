import 'package:flutter/material.dart';

class FolderIcon extends StatelessWidget {
  final String groupKey;
  final String displayName;
  final double size;

  const FolderIcon({
    super.key,
    required this.groupKey,
    required this.displayName,
    this.size = 40,
  });

  static const Map<String, Color> _brandColors = {
    'instagram': Color(0xFFD95B86),
    'google': Color(0xFF3B82F6),
    'github': Color(0xFF334155),
    'shopee': Color(0xFFEA580C),
    'bcamobile': Color(0xFF1D4ED8),
    'spotify': Color(0xFF15803D),
  };

  @override
  Widget build(BuildContext context) {
    final baseColor = _brandColors[groupKey] ?? const Color(0xFF2563EB);
    final initials = displayName.trim().isEmpty
        ? 'AP'
        : displayName
            .trim()
            .substring(0, displayName.trim().length >= 2 ? 2 : 1)
            .toUpperCase();

    return SizedBox(
      width: size,
      height: size,
      child: Stack(
        alignment: Alignment.center,
        children: [
          Container(
            width: size,
            height: size * 0.82,
            margin: EdgeInsets.only(top: size * 0.14),
            decoration: BoxDecoration(
              color: baseColor,
              borderRadius: BorderRadius.circular(size * 0.22),
            ),
          ),
          Positioned(
            top: size * 0.06,
            left: 0,
            child: Container(
              width: size * 0.44,
              height: size * 0.22,
              decoration: BoxDecoration(
                color: baseColor.withValues(alpha: 0.82),
                borderRadius: BorderRadius.only(
                  topLeft: Radius.circular(size * 0.14),
                  topRight: Radius.circular(size * 0.14),
                ),
              ),
            ),
          ),
          Padding(
            padding: EdgeInsets.only(top: size * 0.14),
            child: Text(
              initials,
              style: TextStyle(
                color: Colors.white,
                fontWeight: FontWeight.w700,
                fontSize: size * 0.3,
                letterSpacing: -0.4,
              ),
            ),
          ),
        ],
      ),
    );
  }
}
