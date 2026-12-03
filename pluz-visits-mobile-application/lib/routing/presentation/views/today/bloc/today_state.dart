import 'package:pluz_visits/routing/domain/entities/technician_route.dart';
import 'package:pluz_visits/shared/presentation/utils/enums/bloc_status.dart';
import 'package:pluz_visits/workforce/domain/entities/technician.dart';

class TodayState {
  const TodayState({
    this.status = Status.initial,
    this.technician,
    this.route,
    this.changes = const [],
    this.startingRoute = false,
    this.notice,
    this.errorMessage,
  });

  final Status status;
  final Technician? technician;
  final TechnicianRoute? route;
  final List<RouteChange> changes;
  final bool startingRoute;

  /// Short message shown once (e.g. "Se avisó a María: en camino").
  final String? notice;
  final String? errorMessage;

  RouteStop? get nextStop => route?.currentStop;

  /// Stops after the featured one.
  List<RouteStop> get remainingStops {
    final current = route?.currentAppointmentId;
    return (route?.stops ?? const []).where((s) => s.appointmentId != current).toList();
  }

  /// Stops of the list "Tu ruta en orden" that the technician can drag: pending ones after the featured stop.
  List<RouteStop> get movableStops => remainingStops.where((s) => s.isMovable).toList();

  /// Route after dragging a stop from [oldIndex] to [newIndex] (indexes of [movableStops]). The featured stop and
  /// the closed ones keep their place; the dragged ones take the same slots, so the numbers stay consecutive.
  List<RouteStop>? stopsAfterMove(int oldIndex, int newIndex) {
    final stops = route?.stops;
    final movable = movableStops;
    if (stops == null || oldIndex < 0 || oldIndex >= movable.length || newIndex < 0 || newIndex >= movable.length) {
      return null;
    }
    final ids = movable.map((s) => s.appointmentId).toSet();
    final slots = movable.map((s) => s.order).toList()..sort();
    movable.insert(newIndex, movable.removeAt(oldIndex));
    var next = 0;
    return [for (final s in stops) ids.contains(s.appointmentId) ? movable[next].withOrder(slots[next++]) : s]
      ..sort((a, b) => a.order.compareTo(b.order));
  }

  RouteChange? get latestChange => changes.isEmpty ? null : changes.first;

  TodayState copyWith({
    Status? status,
    Technician? technician,
    TechnicianRoute? route,
    List<RouteChange>? changes,
    bool? startingRoute,
    String? notice,
    bool clearNotice = false,
    String? errorMessage,
    bool clearError = false,
  }) =>
      TodayState(
        status: status ?? this.status,
        technician: technician ?? this.technician,
        route: route ?? this.route,
        changes: changes ?? this.changes,
        startingRoute: startingRoute ?? this.startingRoute,
        notice: clearNotice ? null : (notice ?? this.notice),
        errorMessage: clearError ? null : (errorMessage ?? this.errorMessage),
      );
}
