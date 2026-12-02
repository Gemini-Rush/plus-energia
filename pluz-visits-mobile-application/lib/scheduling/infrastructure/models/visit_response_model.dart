import 'package:pluz_visits/scheduling/domain/entities/visit.dart';
import 'package:pluz_visits/shared/presentation/utils/formatters.dart';

class VisitResponseModel {
  const VisitResponseModel(this.json);

  final Map<String, dynamic> json;

  Visit toDomain() {
    final customer = json['customer'] as Map<String, dynamic>;
    final address = json['address'] as Map<String, dynamic>;
    final photos = ((json['photos'] as List?) ?? const []).cast<Map<String, dynamic>>();
    return Visit(
      id: (json['id'] as num).toInt(),
      requestNumber: json['requestNumber'] as String? ?? '',
      status: json['status'] as String,
      statusLabel: json['statusLabel'] as String? ?? json['status'] as String,
      customerName: customer['fullName'] as String,
      attendeeName: customer['attendeeName'] as String? ?? customer['fullName'] as String,
      maskedPhone: customer['maskedPhone'] as String? ?? '',
      languageLabel: customer['languageLabel'] as String? ?? '',
      street: address['street'] as String,
      reference: address['reference'] as String?,
      district: address['district'] as String?,
      zoneLabel: address['zoneLabel'] as String? ?? '',
      latitude: (address['latitude'] as num).toDouble(),
      longitude: (address['longitude'] as num).toDouble(),
      visitDate: json['visitDate'] == null ? null : parseIsoDate(json['visitDate'] as String),
      windowStart: json['windowStart'] as String?,
      windowEnd: json['windowEnd'] as String?,
      routeOrder: (json['routeOrder'] as num?)?.toInt(),
      estimatedArrival: json['estimatedArrival'] as String?,
      onTheWayAt: json['onTheWayAt'] as String?,
      photos: photos
          .map((p) => PhotoEvidence(
                type: p['type'] as String,
                typeLabel: p['typeLabel'] as String? ?? p['type'] as String,
                accepted: p['reviewStatus'] == 'REVISADA_IA',
                url: p['url'] as String?,
                note: p['note'] as String?,
              ))
          .toList(),
      photosSummary: json['photosSummary'] as String? ?? '',
      chatOpen: json['chatOpen'] as bool? ?? false,
    );
  }
}
