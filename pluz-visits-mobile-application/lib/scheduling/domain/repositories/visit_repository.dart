import 'package:pluz_visits/scheduling/domain/entities/visit.dart';

abstract class VisitRepository {
  Future<List<Visit>> getMyVisits({required DateTime from, required DateTime to});
  Future<Visit> getVisit(int id);
  Future<Visit> confirmCode(int id, String code);
  Future<Visit> complete(int id);
  Future<Visit> markAbsent(int id);
}
