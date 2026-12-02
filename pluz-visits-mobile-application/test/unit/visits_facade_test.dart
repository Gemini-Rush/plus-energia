import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';
import 'package:pluz_visits/scheduling/application/visits_facade_service.dart';
import 'package:pluz_visits/scheduling/domain/repositories/visit_repository.dart';
import 'package:pluz_visits/scheduling/infrastructure/models/visit_response_model.dart';
import 'package:pluz_visits/shared/infrastructure/errors/api_exception.dart';

import '../helpers/fixtures.dart';

class _MockVisitRepository extends Mock implements VisitRepository {}

void main() {
  late _MockVisitRepository repository;
  late VisitsFacadeService facade;

  setUp(() {
    repository = _MockVisitRepository();
    facade = VisitsFacadeService(visitRepository: repository);
  });

  test('rejects codes that are not 4 digits without calling the API', () {
    expect(() => facade.confirmCode(1, '12a'), throwsA(isA<ApiException>()));
    verifyNever(() => repository.confirmCode(any(), any()));
  });

  test('sends a clean 4 digit code', () async {
    when(() => repository.confirmCode(1, '4827'))
        .thenAnswer((_) async => VisitResponseModel(visitJson(status: 'ATENDIENDO')).toDomain());
    final visit = await facade.confirmCode(1, ' 4827 ');
    expect(visit.isAttending, isTrue);
  });

  test('work week goes from Monday to Friday', () async {
    when(() => repository.getMyVisits(from: any(named: 'from'), to: any(named: 'to'))).thenAnswer((_) async => []);
    await facade.workWeek(DateTime(2026, 11, 26));
    verify(() => repository.getMyVisits(from: DateTime(2026, 11, 23), to: DateTime(2026, 11, 27))).called(1);
  });
}
