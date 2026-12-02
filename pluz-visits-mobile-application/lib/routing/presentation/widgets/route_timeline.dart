import 'package:flutter/material.dart';
import 'package:pluz_visits/routing/domain/entities/technician_route.dart';
import 'package:pluz_visits/shared/presentation/utils/formatters.dart';
import 'package:pluz_visits/shared/presentation/utils/ui/theme.dart';
import 'package:pluz_visits/shared/presentation/widgets/status_chip.dart';
import 'package:pluz_visits/shared/presentation/widgets/stop_node.dart';

/// Stops drawn as a line: the order the technician will follow.
class RouteTimeline extends StatelessWidget {
  const RouteTimeline({super.key, required this.stops, required this.onOpen});

  final List<RouteStop> stops;
  final ValueChanged<RouteStop> onOpen;

  @override
  Widget build(BuildContext context) {
    return Column(children: [
      for (var i = 0; i < stops.length; i++)
        IntrinsicHeight(
          child: Row(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            SizedBox(
              width: 34,
              child: Column(children: [
                StopNode(number: stops[i].order, status: stops[i].status, size: 30),
                if (i < stops.length - 1)
                  Expanded(child: Container(width: 2, color: PluzColors.line, margin: const EdgeInsets.symmetric(vertical: 2))),
              ]),
            ),
            const SizedBox(width: 10),
            Expanded(
              child: Padding(
                padding: const EdgeInsets.only(bottom: 10),
                child: Material(
                  color: Colors.white,
                  borderRadius: BorderRadius.circular(14),
                  child: InkWell(
                    borderRadius: BorderRadius.circular(14),
                    onTap: () => onOpen(stops[i]),
                    child: Opacity(
                      opacity: stops[i].isClosed ? 0.6 : 1,
                      child: Padding(
                        padding: const EdgeInsets.fromLTRB(12, 10, 10, 10),
                        child: Row(children: [
                          Expanded(
                            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                              Text(stops[i].customerName, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 15)),
                              const SizedBox(height: 2),
                              Text(
                                stops[i].estimatedArrival != null && !stops[i].isClosed
                                    ? '${windowLabel(stops[i].windowStart, stops[i].windowEnd)}, llegada ${time12(stops[i].estimatedArrival)}'
                                    : windowLabel(stops[i].windowStart, stops[i].windowEnd),
                                style: const TextStyle(color: PluzColors.ink3, fontSize: 12.5),
                              ),
                            ]),
                          ),
                          StatusChip(status: stops[i].status, label: stops[i].displayStatus),
                        ]),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ]),
        ),
    ]);
  }
}
