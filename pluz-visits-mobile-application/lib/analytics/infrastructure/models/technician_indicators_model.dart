import 'package:pluz_visits/analytics/domain/entities/technician_indicators.dart';
import 'package:pluz_visits/shared/presentation/utils/formatters.dart';

class TechnicianIndicatorsModel {
  const TechnicianIndicatorsModel(this.json);

  final Map<String, dynamic> json;

  TechnicianIndicators toDomain() {
    final counts = json['counts'] as Map<String, dynamic>;
    final presence = json['presence'] as Map<String, dynamic>;
    int n(Map<String, dynamic> m, String k) => (m[k] as num?)?.toInt() ?? 0;
    return TechnicianIndicators(
      attended: n(counts, 'attended'),
      pending: n(counts, 'pending'),
      rescheduled: n(counts, 'rescheduled'),
      absent: n(counts, 'absent'),
      presence: (presence['value'] as num?)?.toInt(),
      goal: n(presence, 'goal'),
      gapToGoal: n(presence, 'gapToGoal'),
      goalReached: presence['goalReached'] as bool? ?? false,
      week: ((json['week'] as List?) ?? const []).cast<Map<String, dynamic>>().map((d) => DayBar(
            date: parseIsoDate(d['date'] as String),
            label: d['dayLabel'] as String,
            today: d['today'] as bool? ?? false,
            attended: n(d, 'attended'),
            absent: n(d, 'absent'),
            others: n(d, 'others'),
          )).toList(),
    );
  }
}
