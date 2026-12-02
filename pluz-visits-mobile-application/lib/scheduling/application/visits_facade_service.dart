import 'package:pluz_visits/scheduling/domain/entities/visit.dart';
import 'package:pluz_visits/scheduling/domain/repositories/visit_repository.dart';
import 'package:pluz_visits/shared/infrastructure/errors/api_exception.dart';
import 'package:pluz_visits/shared/presentation/utils/formatters.dart';

class VisitsFacadeService {
  const VisitsFacadeService({required this.visitRepository});

  final VisitRepository visitRepository;

  /// Visits from Monday to Friday of the week of [day].
  Future<List<Visit>> workWeek(DateTime day) {
    final monday = mondayOf(day);
    return visitRepository.getMyVisits(from: monday, to: monday.add(const Duration(days: 4)));
  }

  Future<Visit> visit(int id) => visitRepository.getVisit(id);

  /// Confirms the 4 digit code the customer gives on arrival.
  Future<Visit> confirmCode(int id, String code) {
    final clean = code.trim();
    if (!RegExp(r'^\d{4}$').hasMatch(clean)) {
      throw ApiException(422, 'El código tiene 4 dígitos.');
    }
    return visitRepository.confirmCode(id, clean);
  }

  Future<Visit> complete(int id) => visitRepository.complete(id);

  Future<Visit> markAbsent(int id) => visitRepository.markAbsent(id);
}
