import 'package:pluz_visits/analytics/domain/entities/technician_indicators.dart';

abstract class IndicatorsRepository {
  Future<TechnicianIndicators> getMyIndicators(IndicatorsPeriod period);
}
