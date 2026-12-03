import 'package:flutter/material.dart';
import 'package:pluz_visits/routing/domain/entities/technician_route.dart';
import 'package:pluz_visits/shared/presentation/utils/formatters.dart';
import 'package:pluz_visits/shared/presentation/utils/ui/theme.dart';
import 'package:pluz_visits/shared/presentation/widgets/status_chip.dart';
import 'package:pluz_visits/shared/presentation/widgets/stop_node.dart';

/// Stops drawn as a line: the order the technician will follow. Pending stops can be dragged
/// (long press, then move) to change the order; [onReorder] receives the indexes among those pending stops.
class RouteTimeline extends StatelessWidget {
  const RouteTimeline({super.key, required this.stops, required this.onOpen, this.onReorder});

  final List<RouteStop> stops;
  final ValueChanged<RouteStop> onOpen;
  final void Function(int oldIndex, int newIndex)? onReorder;

  @override
  Widget build(BuildContext context) {
    final fixed = [for (var i = 0; i < stops.length; i++) if (!stops[i].isMovable || onReorder == null) i];
    final movable = [for (var i = 0; i < stops.length; i++) if (stops[i].isMovable && onReorder != null) i];
    return Column(children: [
      for (final i in fixed) _row(i),
      if (movable.isNotEmpty)
        ReorderableListView(
          shrinkWrap: true,
          physics: const NeverScrollableScrollPhysics(),
          buildDefaultDragHandles: false,
          proxyDecorator: (child, index, animation) => Material(color: Colors.transparent, elevation: 6, child: child),
          onReorderItem: (oldIndex, newIndex) => onReorder!(oldIndex, newIndex),
          children: [
            for (var j = 0; j < movable.length; j++)
              ReorderableDelayedDragStartListener(key: ValueKey(stops[movable[j]].appointmentId), index: j, child: _row(movable[j])),
          ],
        ),
    ]);
  }

  Widget _row(int i) {
    return Column(children: [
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
