import 'package:pluz_visits/routing/domain/entities/technician_route.dart';

abstract class RouteRepository {
  Future<TechnicianRoute> getMyRoute({DateTime? date});
  Future<TechnicianRoute> startRoute();
  Future<List<RouteChange>> getMyRouteChanges();
}
