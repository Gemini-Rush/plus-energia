import 'package:pluz_visits/routing/domain/entities/technician_route.dart';
import 'package:pluz_visits/shared/presentation/utils/formatters.dart';

class TechnicianRouteModel {
  const TechnicianRouteModel(this.json);

  final Map<String, dynamic> json;

  TechnicianRoute toDomain() {
    final stops = ((json['stops'] as List?) ?? const []).cast<Map<String, dynamic>>();
    return TechnicianRoute(
      technicianName: json['technicianName'] as String,
      date: parseIsoDate(json['date'] as String),
      started: json['started'] as bool? ?? false,
      startedAt: json['startedAt'] as String?,
      baseLatitude: (json['baseLatitude'] as num).toDouble(),
      baseLongitude: (json['baseLongitude'] as num).toDouble(),
      totalStops: (json['totalStops'] as num?)?.toInt() ?? stops.length,
      closedStops: (json['closedStops'] as num?)?.toInt() ?? 0,
      currentAppointmentId: (json['currentAppointmentId'] as num?)?.toInt(),
      stops: [
        for (var i = 0; i < stops.length; i++) _stop(stops[i], i + 1),
      ],
    );
  }

  static RouteStop _stop(Map<String, dynamic> s, int fallbackOrder) => RouteStop(
        order: (s['order'] as num?)?.toInt() ?? fallbackOrder,
        appointmentId: (s['appointmentId'] as num).toInt(),
        customerName: s['customerName'] as String,
        attendeeName: s['attendeeName'] as String? ?? s['customerName'] as String,
        street: s['street'] as String,
        reference: s['reference'] as String?,
        district: s['district'] as String?,
        latitude: (s['latitude'] as num).toDouble(),
        longitude: (s['longitude'] as num).toDouble(),
        languageLabel: s['languageLabel'] as String? ?? '',
        windowStart: s['windowStart'] as String,
        windowEnd: s['windowEnd'] as String,
        estimatedArrival: s['estimatedArrival'] as String?,
        status: s['status'] as String,
        statusLabel: s['statusLabel'] as String? ?? s['status'] as String,
        onTheWay: s['onTheWay'] as bool? ?? false,
        current: s['current'] as bool? ?? false,
        photosSummary: s['photosSummary'] as String? ?? '',
      );
}

class RouteChangeModel {
  const RouteChangeModel(this.json);

  final Map<String, dynamic> json;

  RouteChange toDomain() => RouteChange(
        kind: json['kind'] as String,
        message: json['message'] as String,
        createdAt: json['createdAt'] as String,
      );
}
