import 'package:pluz_visits/analytics/domain/entities/technician_indicators.dart';
import 'package:pluz_visits/analytics/infrastructure/models/technician_indicators_model.dart';
import 'package:pluz_visits/analytics/infrastructure/repositories/constants/analytics_api_constants.dart';
import 'package:pluz_visits/shared/infrastructure/http/api_client.dart';

class IndicatorsRemoteDataProvider {
  IndicatorsRemoteDataProvider({required this.api});

  final ApiClient api;

  Future<TechnicianIndicatorsModel> getMyIndicators(IndicatorsPeriod period) async => TechnicianIndicatorsModel(
      await api.get(AnalyticsApiConstants.myIndicators, query: {'period': period == IndicatorsPeriod.day ? 'DAY' : 'WEEK'})
          as Map<String, dynamic>);
}
