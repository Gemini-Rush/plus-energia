import 'package:pluz_visits/scheduling/infrastructure/models/visit_response_model.dart';
import 'package:pluz_visits/scheduling/infrastructure/repositories/constants/scheduling_api_constants.dart';
import 'package:pluz_visits/shared/infrastructure/http/api_client.dart';
import 'package:pluz_visits/shared/presentation/utils/formatters.dart';

class VisitRemoteDataProvider {
  VisitRemoteDataProvider({required this.api});

  final ApiClient api;

  Future<List<VisitResponseModel>> getMyVisits(DateTime from, DateTime to) async =>
      ((await api.get(SchedulingApiConstants.myVisits, query: {'from': isoDate(from), 'to': isoDate(to)})) as List)
          .map((j) => VisitResponseModel(j as Map<String, dynamic>))
          .toList();

  Future<VisitResponseModel> getVisit(int id) async =>
      VisitResponseModel(await api.get(SchedulingApiConstants.visit(id)) as Map<String, dynamic>);

  Future<VisitResponseModel> confirmCode(int id, String code) async => VisitResponseModel(
      await api.post(SchedulingApiConstants.codeConfirmations(id), body: {'code': code}) as Map<String, dynamic>);

  Future<VisitResponseModel> complete(int id) async =>
      VisitResponseModel(await api.post(SchedulingApiConstants.completion(id)) as Map<String, dynamic>);

  Future<VisitResponseModel> markAbsent(int id) async =>
      VisitResponseModel(await api.post(SchedulingApiConstants.absence(id)) as Map<String, dynamic>);
}
