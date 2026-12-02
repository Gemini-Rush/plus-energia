import 'package:pluz_visits/analytics/domain/entities/technician_indicators.dart';
import 'package:pluz_visits/analytics/domain/repositories/indicators_repository.dart';

class IndicatorsFacadeService {
  const IndicatorsFacadeService({required this.indicatorsRepository});

  final IndicatorsRepository indicatorsRepository;

  Future<TechnicianIndicators> mine(IndicatorsPeriod period) => indicatorsRepository.getMyIndicators(period);
}
