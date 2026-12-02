import 'package:flutter/material.dart';

/// Pluz palette: navy for structure, blue for actions, amber for "what happens now"
/// (current stop, visit code, goal). Status colors are shared with the contractor web panel.
class PluzColors {
  static const navy = Color(0xFF0E1B3D);
  static const navy2 = Color(0xFF1A3274);
  static const blue = Color(0xFF1B4DB1);
  static const blueSoft = Color(0xFFE7EEFB);
  static const amber = Color(0xFFF5A623);
  static const amberSoft = Color(0xFFFFF3DC);
  static const ink = Color(0xFF17203A);
  static const ink2 = Color(0xFF4C5670);
  static const ink3 = Color(0xFF7B8499);
  static const line = Color(0xFFDDE3EC);
  static const line2 = Color(0xFFEDF1F6);
  static const paper = Color(0xFFF2F4F8);
  static const surface = Colors.white;

  static const pending = Color(0xFF8A5A00);
  static const pendingBg = Color(0xFFFFF4DB);
  static const confirmed = Color(0xFF1B4DB1);
  static const confirmedBg = Color(0xFFE7EEFB);
  static const rescheduled = Color(0xFF6D4AC2);
  static const rescheduledBg = Color(0xFFEFEAFB);
  static const attending = Color(0xFF0E7C86);
  static const attendingBg = Color(0xFFDFF4F5);
  static const attended = Color(0xFF1E7B3F);
  static const attendedBg = Color(0xFFE3F4E8);
  static const absent = Color(0xFFB42318);
  static const absentBg = Color(0xFFFDE7E5);
  static const cancelled = Color(0xFF5B6472);
  static const cancelledBg = Color(0xFFEEF0F3);
}

ThemeData buildPluzTheme() {
  const scheme = ColorScheme(
    brightness: Brightness.light,
    primary: PluzColors.blue,
    onPrimary: Colors.white,
    secondary: PluzColors.amber,
    onSecondary: PluzColors.navy,
    error: PluzColors.absent,
    onError: Colors.white,
    surface: PluzColors.surface,
    onSurface: PluzColors.ink,
  );
  final base = ThemeData(useMaterial3: true, colorScheme: scheme, fontFamily: 'Inter');
  return base.copyWith(
    scaffoldBackgroundColor: PluzColors.paper,
    textTheme: base.textTheme.apply(bodyColor: PluzColors.ink, displayColor: PluzColors.ink).copyWith(
          headlineSmall: const TextStyle(fontSize: 22, fontWeight: FontWeight.w700, letterSpacing: -0.3, color: PluzColors.ink),
          titleMedium: const TextStyle(fontSize: 16, fontWeight: FontWeight.w600, color: PluzColors.ink),
          bodyMedium: const TextStyle(fontSize: 14, height: 1.4, color: PluzColors.ink),
          bodySmall: const TextStyle(fontSize: 12.5, color: PluzColors.ink3),
        ),
    filledButtonTheme: FilledButtonThemeData(
      style: FilledButton.styleFrom(
        minimumSize: const Size.fromHeight(52),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
        textStyle: const TextStyle(fontFamily: 'Inter', fontSize: 16, fontWeight: FontWeight.w600),
      ),
    ),
    outlinedButtonTheme: OutlinedButtonThemeData(
      style: OutlinedButton.styleFrom(
        minimumSize: const Size.fromHeight(52),
        foregroundColor: PluzColors.blue,
        side: const BorderSide(color: PluzColors.line, width: 1.5),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
        textStyle: const TextStyle(fontFamily: 'Inter', fontSize: 15, fontWeight: FontWeight.w600),
      ),
    ),
    inputDecorationTheme: InputDecorationTheme(
      filled: true,
      fillColor: Colors.white,
      contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 14),
      border: OutlineInputBorder(borderRadius: BorderRadius.circular(12), borderSide: const BorderSide(color: PluzColors.line)),
      enabledBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(12), borderSide: const BorderSide(color: PluzColors.line)),
      focusedBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(12), borderSide: const BorderSide(color: PluzColors.blue, width: 2)),
    ),
    snackBarTheme: const SnackBarThemeData(behavior: SnackBarBehavior.floating, backgroundColor: PluzColors.navy),
    navigationBarTheme: NavigationBarThemeData(
      backgroundColor: Colors.white,
      indicatorColor: PluzColors.blueSoft,
      height: 68,
      labelTextStyle: WidgetStateProperty.resolveWith((states) => TextStyle(
            fontFamily: 'Inter',
            fontSize: 12,
            fontWeight: FontWeight.w600,
            color: states.contains(WidgetState.selected) ? PluzColors.blue : PluzColors.ink3,
          )),
      iconTheme: WidgetStateProperty.resolveWith((states) =>
          IconThemeData(color: states.contains(WidgetState.selected) ? PluzColors.blue : PluzColors.ink3)),
    ),
  );
}
