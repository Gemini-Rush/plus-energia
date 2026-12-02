import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:go_router/go_router.dart';
import 'package:latlong2/latlong.dart';
import 'package:pluz_visits/routing/domain/entities/technician_route.dart';
import 'package:pluz_visits/routing/presentation/views/today/bloc/today_bloc.dart';
import 'package:pluz_visits/routing/presentation/views/today/bloc/today_event.dart';
import 'package:pluz_visits/routing/presentation/views/today/bloc/today_state.dart';
import 'package:pluz_visits/shared/presentation/utils/formatters.dart';
import 'package:pluz_visits/shared/presentation/utils/navigation_launcher.dart';
import 'package:pluz_visits/shared/presentation/utils/ui/theme.dart';
import 'package:pluz_visits/shared/presentation/widgets/empty_state.dart';
import 'package:pluz_visits/shared/presentation/widgets/status_chip.dart';
import 'package:pluz_visits/shared/presentation/widgets/stop_node.dart';

/// Real map (OpenStreetMap) with the day's route: base, numbered stops in order and the stop the
/// technician is heading to highlighted with the amber ring.
class RouteMapScreen extends StatelessWidget {
  const RouteMapScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return BlocBuilder<TodayBloc, TodayState>(builder: (context, state) {
      final route = state.route;
      if (route == null) return const Center(child: CircularProgressIndicator());
      if (route.stops.isEmpty) {
        return const SafeArea(child: EmptyState(icon: Icons.map_outlined, title: 'Sin paradas hoy', message: 'Tu mapa se llena cuando te asignan visitas.'));
      }
      final base = LatLng(route.baseLatitude, route.baseLongitude);
      final points = [base, ...route.stops.map((s) => LatLng(s.latitude, s.longitude))];
      final current = route.currentStop;
      return Stack(children: [
        FlutterMap(
          options: MapOptions(
            initialCameraFit: CameraFit.bounds(bounds: LatLngBounds.fromPoints(points), padding: const EdgeInsets.fromLTRB(48, 120, 48, 320)),
            interactionOptions: const InteractionOptions(flags: InteractiveFlag.all & ~InteractiveFlag.rotate),
          ),
          children: [
            TileLayer(
              urlTemplate: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
              userAgentPackageName: 'pe.pluzenergia.visits',
            ),
            PolylineLayer(polylines: [
              Polyline(points: points, color: PluzColors.blue.withValues(alpha: 0.85), strokeWidth: 5),
            ]),
            MarkerLayer(markers: [
              Marker(
                point: base,
                width: 22,
                height: 22,
                child: Container(
                  decoration: BoxDecoration(color: PluzColors.navy, borderRadius: BorderRadius.circular(5), border: Border.all(color: Colors.white, width: 3)),
                ),
              ),
              for (final s in route.stops)
                Marker(
                  point: LatLng(s.latitude, s.longitude),
                  width: 44,
                  height: 44,
                  child: GestureDetector(
                    onTap: () => context.push('/visitas/${s.appointmentId}'),
                    child: Center(child: StopNode(number: s.order, status: s.status, current: s.appointmentId == current?.appointmentId, size: 32)),
                  ),
                ),
            ]),
            RichAttributionWidget(attributions: [TextSourceAttribution('OpenStreetMap')]),
          ],
        ),
        Positioned(
          left: 12,
          right: 12,
          top: MediaQuery.of(context).padding.top + 10,
          child: _MapHeader(route: route),
        ),
        DraggableScrollableSheet(
          initialChildSize: 0.34,
          minChildSize: 0.16,
          maxChildSize: 0.85,
          builder: (context, controller) => Container(
            decoration: const BoxDecoration(
              color: PluzColors.paper,
              borderRadius: BorderRadius.vertical(top: Radius.circular(24)),
              boxShadow: [BoxShadow(color: Color(0x330E1B3D), blurRadius: 18, offset: Offset(0, -4))],
            ),
            child: ListView(controller: controller, padding: const EdgeInsets.fromLTRB(16, 10, 16, 24), children: [
              Center(child: Container(width: 44, height: 5, decoration: BoxDecoration(color: PluzColors.line, borderRadius: BorderRadius.circular(3)))),
              const SizedBox(height: 12),
              if (current != null) ...[
                FilledButton.icon(
                  onPressed: () => openDirections(current.latitude, current.longitude),
                  icon: const Icon(Icons.navigation_outlined),
                  label: Text('Cómo llegar a ${current.customerName.split(' ').first}'),
                ),
                const SizedBox(height: 14),
              ],
              for (final s in route.stops) _StopRow(stop: s, current: s.appointmentId == current?.appointmentId),
            ]),
          ),
        ),
      ]);
    });
  }
}

class _MapHeader extends StatelessWidget {
  const _MapHeader({required this.route});

  final TechnicianRoute route;

  @override
  Widget build(BuildContext context) {
    return Material(
      elevation: 3,
      shadowColor: const Color(0x330E1B3D),
      borderRadius: BorderRadius.circular(16),
      color: Colors.white,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(14, 10, 6, 10),
        child: Row(children: [
          const Icon(Icons.route, color: PluzColors.blue),
          const SizedBox(width: 10),
          Expanded(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, mainAxisSize: MainAxisSize.min, children: [
              Text('Ruta del ${shortDate(route.date).toLowerCase()}', style: const TextStyle(fontWeight: FontWeight.w700)),
              Text('${route.totalStops} paradas, ${route.closedStops} cerradas', style: const TextStyle(color: PluzColors.ink3, fontSize: 12.5)),
            ]),
          ),
          IconButton(
            tooltip: 'Actualizar',
            onPressed: () => context.read<TodayBloc>().add(const TodayRefreshed()),
            icon: const Icon(Icons.refresh),
          ),
        ]),
      ),
    );
  }
}

class _StopRow extends StatelessWidget {
  const _StopRow({required this.stop, required this.current});

  final RouteStop stop;
  final bool current;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 8),
      child: Material(
        color: Colors.white,
        borderRadius: BorderRadius.circular(14),
        child: InkWell(
          borderRadius: BorderRadius.circular(14),
          onTap: () => context.push('/visitas/${stop.appointmentId}'),
          child: Container(
            padding: const EdgeInsets.all(12),
            decoration: BoxDecoration(
              borderRadius: BorderRadius.circular(14),
              border: Border.all(color: current ? PluzColors.amber : Colors.transparent, width: 2),
            ),
            child: Row(children: [
              StopNode(number: stop.order, status: stop.status, size: 30),
              const SizedBox(width: 12),
              Expanded(
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Text(stop.customerName, style: const TextStyle(fontWeight: FontWeight.w600)),
                  Text(
                    stop.estimatedArrival != null && !stop.isClosed
                        ? '${current ? 'Vas aquí. ' : ''}Llegada ${time12(stop.estimatedArrival)}'
                        : windowLabel(stop.windowStart, stop.windowEnd),
                    style: const TextStyle(color: PluzColors.ink3, fontSize: 12.5),
                  ),
                ]),
              ),
              StatusChip(status: stop.status, label: stop.displayStatus),
            ]),
          ),
        ),
      ),
    );
  }
}
