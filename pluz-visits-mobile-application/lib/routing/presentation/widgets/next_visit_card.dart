import 'package:flutter/material.dart';
import 'package:pluz_visits/routing/domain/entities/technician_route.dart';
import 'package:pluz_visits/shared/presentation/utils/formatters.dart';
import 'package:pluz_visits/shared/presentation/utils/ui/theme.dart';
import 'package:pluz_visits/shared/presentation/widgets/status_chip.dart';
import 'package:pluz_visits/shared/presentation/widgets/stop_node.dart';

/// The visit the technician has to focus on now.
class NextVisitCard extends StatelessWidget {
  const NextVisitCard({super.key, required this.stop, required this.routeStarted, required this.onOpen});

  final RouteStop stop;
  final bool routeStarted;
  final VoidCallback onOpen;

  @override
  Widget build(BuildContext context) {
    final title = stop.isAttending ? 'Visita en curso' : (routeStarted ? 'Vas a esta visita' : 'Primera visita del día');
    return Container(
      decoration: BoxDecoration(
        color: Colors.white,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: routeStarted ? PluzColors.amber : PluzColors.line, width: routeStarted ? 2 : 1),
      ),
      padding: const EdgeInsets.all(16),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(children: [
          Expanded(child: Text(title, style: const TextStyle(fontWeight: FontWeight.w600, color: PluzColors.ink2))),
          StatusChip(status: stop.status, label: stop.displayStatus),
        ]),
        const SizedBox(height: 12),
        Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
          StopNode(number: stop.order, status: stop.status, current: routeStarted, size: 40),
          const SizedBox(width: 14),
          Expanded(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(stop.customerName, style: const TextStyle(fontSize: 19, fontWeight: FontWeight.w700, letterSpacing: -0.2)),
              const SizedBox(height: 2),
              Text([stop.street, if (stop.district != null) stop.district!].join(', '),
                  style: const TextStyle(color: PluzColors.ink2)),
              if (stop.reference != null) Text(stop.reference!, style: const TextStyle(color: PluzColors.ink3, fontSize: 13)),
            ]),
          ),
        ]),
        const SizedBox(height: 14),
        Wrap(spacing: 8, runSpacing: 8, children: [
          _Fact(icon: Icons.schedule, text: windowLabel(stop.windowStart, stop.windowEnd)),
          if (stop.estimatedArrival != null && !stop.isAttending)
            _Fact(icon: Icons.near_me_outlined, text: 'Llegas ${time12(stop.estimatedArrival)}', strong: true),
          _Fact(icon: Icons.translate, text: stop.languageLabel),
          _Fact(icon: Icons.photo_camera_outlined, text: stop.photosSummary, warn: stop.photosSummary != 'Fotos listas'),
        ]),
        const SizedBox(height: 14),
        FilledButton(onPressed: onOpen, child: Text(stop.isAttending ? 'Continuar la visita' : 'Ver visita y código')),
      ]),
    );
  }
}

class _Fact extends StatelessWidget {
  const _Fact({required this.icon, required this.text, this.strong = false, this.warn = false});

  final IconData icon;
  final String text;
  final bool strong;
  final bool warn;

  @override
  Widget build(BuildContext context) {
    final fg = warn ? PluzColors.pending : (strong ? PluzColors.blue : PluzColors.ink2);
    final bg = warn ? PluzColors.pendingBg : (strong ? PluzColors.blueSoft : PluzColors.line2);
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
      decoration: BoxDecoration(color: bg, borderRadius: BorderRadius.circular(10)),
      child: Row(mainAxisSize: MainAxisSize.min, children: [
        Icon(icon, size: 15, color: fg),
        const SizedBox(width: 6),
        Text(text, style: TextStyle(color: fg, fontSize: 13, fontWeight: FontWeight.w600)),
      ]),
    );
  }
}
