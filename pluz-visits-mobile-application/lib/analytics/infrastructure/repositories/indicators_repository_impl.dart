import 'package:pluz_visits/analytics/domain/entities/technician_indicators.dart';
import 'package:pluz_visits/analytics/domain/repositories/indicators_repository.dart';
import 'package:pluz_visits/analytics/infrastructure/data_sources/indicators_remote_data_provider.dart';

class IndicatorsRepositoryImpl implements IndicatorsRepository {
  const IndicatorsRepositoryImpl({required this.remote});

  final IndicatorsRemoteDataProvider remote;

  @override
  Future<TechnicianIndicators> getMyIndicators(IndicatorsPeriod period) async =>
      (await remote.getMyIndicators(period)).toDomain();
}
