import 'package:pluz_visits/routing/infrastructure/models/technician_route_model.dart';
import 'package:pluz_visits/routing/infrastructure/repositories/constants/routing_api_constants.dart';
import 'package:pluz_visits/shared/infrastructure/http/api_client.dart';
import 'package:pluz_visits/shared/presentation/utils/formatters.dart';

class RouteRemoteDataProvider {
  RouteRemoteDataProvider({required this.api});

  final ApiClient api;

  Future<TechnicianRouteModel> getMyRoute({DateTime? date}) async => TechnicianRouteModel(
      await api.get(RoutingApiConstants.myRoute, query: date == null ? null : {'date': isoDate(date)}) as Map<String, dynamic>);

  Future<TechnicianRouteModel> startRoute() async =>
      TechnicianRouteModel(await api.post(RoutingApiConstants.startRoute) as Map<String, dynamic>);

  Future<TechnicianRouteModel> reorderRoute(List<int> appointmentIds) async => TechnicianRouteModel(
      await api.put(RoutingApiConstants.reorderRoute, body: {'appointmentIds': appointmentIds}) as Map<String, dynamic>);

  Future<List<RouteChangeModel>> getMyRouteChanges() async =>
      ((await api.get(RoutingApiConstants.myRouteChanges)) as List)
          .map((j) => RouteChangeModel(j as Map<String, dynamic>))
          .toList();
}
