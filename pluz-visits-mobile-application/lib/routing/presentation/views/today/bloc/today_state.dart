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
