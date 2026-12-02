import 'package:pluz_visits/shared/infrastructure/http/api_client.dart';
import 'package:pluz_visits/workforce/infrastructure/models/technician_response_model.dart';
import 'package:pluz_visits/workforce/infrastructure/repositories/constants/workforce_api_constants.dart';

class TechnicianRemoteDataProvider {
  TechnicianRemoteDataProvider({required this.api});

  final ApiClient api;

  Future<TechnicianResponseModel> getMe() async =>
      TechnicianResponseModel(await api.get(WorkforceApiConstants.me) as Map<String, dynamic>);
}
