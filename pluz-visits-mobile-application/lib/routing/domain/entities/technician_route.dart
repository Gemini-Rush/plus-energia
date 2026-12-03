/// A stop of the technician's route. [current] is the next customer to visit (or the one being attended).
class RouteStop {
  const RouteStop({
    required this.order,
    required this.appointmentId,
    required this.customerName,
    required this.attendeeName,
    required this.street,
    this.reference,
    this.district,
    required this.latitude,
    required this.longitude,
    required this.languageLabel,
    required this.windowStart,
    required this.windowEnd,
    this.estimatedArrival,
    required this.status,
    required this.statusLabel,
    required this.onTheWay,
    required this.current,
    required this.photosSummary,
  });

  final int order;
  final int appointmentId;
  final String customerName;
  final String attendeeName;
  final String street;
  final String? reference;
  final String? district;
  final double latitude;
  final double longitude;
  final String languageLabel;
  final String windowStart;
  final String windowEnd;
  final String? estimatedArrival;
  final String status;
  final String statusLabel;
  final bool onTheWay;
  final bool current;
  final String photosSummary;

  RouteStop withOrder(int newOrder) => RouteStop(
        order: newOrder,
        appointmentId: appointmentId,
        customerName: customerName,
        attendeeName: attendeeName,
        street: street,
        reference: reference,
        district: district,
        latitude: latitude,
        longitude: longitude,
        languageLabel: languageLabel,
        windowStart: windowStart,
        windowEnd: windowEnd,
        estimatedArrival: estimatedArrival,
        status: status,
        statusLabel: statusLabel,
        onTheWay: onTheWay,
        current: current,
        photosSummary: photosSummary,
      );

  /// Pending visit the technician may still move: not closed and not being attended.
  bool get isMovable => !isClosed && !isAttending;

  bool get isClosed => status == 'ATENDIDO' || status == 'AUSENTE' || status == 'CANCELADO';
  bool get isAttending => status == 'ATENDIENDO';

  /// Label shown in chips: "En camino" while the customer is notified.
  String get displayStatus => onTheWay ? 'En camino' : statusLabel;
}

/// Ordered route of the technician for a date.
class TechnicianRoute {
  const TechnicianRoute({
    required this.technicianName,
    required this.date,
    required this.started,
    this.startedAt,
    required this.baseLatitude,
    required this.baseLongitude,
    required this.totalStops,
    required this.closedStops,
    this.currentAppointmentId,
    required this.stops,
  });

  final String technicianName;
  final DateTime date;
  final bool started;
  final String? startedAt;
  final double baseLatitude;
  final double baseLongitude;
  final int totalStops;
  final int closedStops;
  final int? currentAppointmentId;
  final List<RouteStop> stops;

  TechnicianRoute withStops(List<RouteStop> newStops) => TechnicianRoute(
        technicianName: technicianName,
        date: date,
        started: started,
        startedAt: startedAt,
        baseLatitude: baseLatitude,
        baseLongitude: baseLongitude,
        totalStops: totalStops,
        closedStops: closedStops,
        currentAppointmentId: currentAppointmentId,
        stops: newStops,
      );

  RouteStop? get currentStop {
    for (final s in stops) {
      if (s.appointmentId == currentAppointmentId) return s;
    }
    return null;
  }

  bool get finished => totalStops > 0 && closedStops == totalStops;
  int get pendingStops => totalStops - closedStops;
}

class RouteChange {
  const RouteChange({required this.kind, required this.message, required this.createdAt});

  final String kind;
  final String message;
  final String createdAt;
}
