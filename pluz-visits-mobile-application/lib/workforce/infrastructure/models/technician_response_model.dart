import 'package:pluz_visits/workforce/domain/entities/technician.dart';

class TechnicianResponseModel {
  const TechnicianResponseModel(this.json);

  final Map<String, dynamic> json;

  Technician toDomain() => Technician(
        id: (json['id'] as num).toInt(),
        fullName: json['fullName'] as String,
        initials: json['initials'] as String? ?? '',
        zoneLabel: json['zoneLabel'] as String? ?? '',
        languages: ((json['languages'] as List?) ?? const [])
            .map((l) => (l as Map<String, dynamic>)['label'] as String)
            .toList(),
        contractorName: json['contractorName'] as String? ?? '',
      );
}
