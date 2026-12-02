import 'package:flutter/material.dart';
import 'package:pluz_visits/shared/presentation/utils/ui/theme.dart';

/// Colors for each appointment status (same as the web panel).
({Color fg, Color bg}) statusColors(String status) {
  switch (status) {
    case 'CONFIRMADO':
      return (fg: PluzColors.confirmed, bg: PluzColors.confirmedBg);
    case 'REPROGRAMADO':
      return (fg: PluzColors.rescheduled, bg: PluzColors.rescheduledBg);
    case 'ATENDIENDO':
      return (fg: PluzColors.attending, bg: PluzColors.attendingBg);
    case 'ATENDIDO':
      return (fg: PluzColors.attended, bg: PluzColors.attendedBg);
    case 'AUSENTE':
      return (fg: PluzColors.absent, bg: PluzColors.absentBg);
    case 'CANCELADO':
      return (fg: PluzColors.cancelled, bg: PluzColors.cancelledBg);
    default:
      return (fg: PluzColors.pending, bg: PluzColors.pendingBg);
  }
}

class StatusChip extends StatelessWidget {
  const StatusChip({super.key, required this.status, required this.label});

  final String status;
  final String label;

  @override
  Widget build(BuildContext context) {
    final c = statusColors(status);
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(color: c.bg, borderRadius: BorderRadius.circular(999)),
      child: Row(mainAxisSize: MainAxisSize.min, children: [
        Container(width: 6, height: 6, decoration: BoxDecoration(color: c.fg, shape: BoxShape.circle)),
        const SizedBox(width: 6),
        Text(label, style: TextStyle(color: c.fg, fontSize: 12, fontWeight: FontWeight.w600)),
      ]),
    );
  }
}
