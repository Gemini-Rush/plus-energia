import 'package:flutter/material.dart';
import 'package:pluz_visits/shared/presentation/utils/ui/theme.dart';
import 'package:pluz_visits/shared/presentation/widgets/status_chip.dart';

/// Numbered circle of a stop. Closed stops take their status color; the current one gets the amber ring.
class StopNode extends StatelessWidget {
  const StopNode({super.key, required this.number, required this.status, this.current = false, this.size = 30});

  final int number;
  final String status;
  final bool current;
  final double size;

  @override
  Widget build(BuildContext context) {
    final closedOrActive = status == 'ATENDIDO' || status == 'AUSENTE' || status == 'ATENDIENDO';
    final color = closedOrActive ? statusColors(status).fg : PluzColors.blue;
    return Container(
      width: size,
      height: size,
      alignment: Alignment.center,
      decoration: BoxDecoration(
        color: color,
        shape: BoxShape.circle,
        border: Border.all(color: Colors.white, width: 2),
        boxShadow: current ? const [BoxShadow(color: PluzColors.amber, spreadRadius: 3)] : null,
      ),
      child: Text('$number', style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w700, fontSize: 13)),
    );
  }
}
