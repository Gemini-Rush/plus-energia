import 'package:pluz_visits/routing/domain/entities/technician_route.dart';
import 'package:pluz_visits/routing/domain/repositories/route_repository.dart';

class RoutingFacadeService {
  const RoutingFacadeService({required this.routeRepository});

  final RouteRepository routeRepository;

  Future<TechnicianRoute> todayRoute() => routeRepository.getMyRoute();

  /// Starts today's route: the first customer receives "en camino" with ETA and visit code.
  Future<TechnicianRoute> startRoute() => routeRepository.startRoute();

  /// Saves the order the technician chose for his pending visits; the answer has the new ETAs.
  Future<TechnicianRoute> reorderRoute(List<int> appointmentIds) => routeRepository.reorderRoute(appointmentIds);

  Future<List<RouteChange>> todayChanges() => routeRepository.getMyRouteChanges();
}
