import 'package:pluz_visits/scheduling/domain/entities/visit.dart';
import 'package:pluz_visits/scheduling/domain/repositories/visit_repository.dart';
import 'package:pluz_visits/scheduling/infrastructure/data_sources/visit_remote_data_provider.dart';

class VisitRepositoryImpl implements VisitRepository {
  const VisitRepositoryImpl({required this.remote});

  final VisitRemoteDataProvider remote;

  @override
  Future<List<Visit>> getMyVisits({required DateTime from, required DateTime to}) async =>
      (await remote.getMyVisits(from, to)).map((m) => m.toDomain()).toList();

  @override
  Future<Visit> getVisit(int id) async => (await remote.getVisit(id)).toDomain();

  @override
  Future<Visit> confirmCode(int id, String code) async => (await remote.confirmCode(id, code)).toDomain();

  @override
  Future<Visit> complete(int id) async => (await remote.complete(id)).toDomain();

  @override
  Future<Visit> markAbsent(int id) async => (await remote.markAbsent(id)).toDomain();
}
