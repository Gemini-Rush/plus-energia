import 'package:pluz_visits/routing/domain/entities/technician_route.dart';
import 'package:pluz_visits/routing/domain/repositories/route_repository.dart';

class RoutingFacadeService {
  const RoutingFacadeService({required this.routeRepository});

  final RouteRepository routeRepository;

  Future<TechnicianRoute> todayRoute() => routeRepository.getMyRoute();

  /// Starts today's route: the first customer receives "en camino" with ETA and visit code.
  Future<TechnicianRoute> startRoute() => routeRepository.startRoute();

  Future<List<RouteChange>> todayChanges() => routeRepository.getMyRouteChanges();
}
