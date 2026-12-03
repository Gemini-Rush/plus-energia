import 'package:pluz_visits/routing/domain/entities/technician_route.dart';
import 'package:pluz_visits/routing/domain/repositories/route_repository.dart';
import 'package:pluz_visits/routing/infrastructure/data_sources/route_remote_data_provider.dart';

class RouteRepositoryImpl implements RouteRepository {
  const RouteRepositoryImpl({required this.remote});

  final RouteRemoteDataProvider remote;

  @override
  Future<TechnicianRoute> getMyRoute({DateTime? date}) async => (await remote.getMyRoute(date: date)).toDomain();

  @override
  Future<TechnicianRoute> startRoute() async => (await remote.startRoute()).toDomain();

  @override
  Future<TechnicianRoute> reorderRoute(List<int> appointmentIds) async =>
      (await remote.reorderRoute(appointmentIds)).toDomain();

  @override
  Future<List<RouteChange>> getMyRouteChanges() async =>
      (await remote.getMyRouteChanges()).map((m) => m.toDomain()).toList();
}
