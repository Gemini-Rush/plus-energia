import 'package:bloc_test/bloc_test.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';
import 'package:pluz_visits/scheduling/application/visits_facade_service.dart';
import 'package:pluz_visits/scheduling/infrastructure/models/visit_response_model.dart';
import 'package:pluz_visits/scheduling/presentation/views/visit_detail/bloc/visit_detail_bloc.dart';
import 'package:pluz_visits/scheduling/presentation/views/visit_detail/bloc/visit_detail_event.dart';
import 'package:pluz_visits/scheduling/presentation/views/visit_detail/bloc/visit_detail_state.dart';
import 'package:pluz_visits/shared/infrastructure/errors/api_exception.dart';
import 'package:pluz_visits/shared/presentation/utils/enums/bloc_status.dart';

import '../helpers/fixtures.dart';

class _MockVisits extends Mock implements VisitsFacadeService {}

void main() {
  late _MockVisits visits;
  final waiting = VisitResponseModel(visitJson()).toDomain();
  final attending = VisitResponseModel(visitJson(status: 'ATENDIENDO', chatOpen: true)).toDomain();
  final attended = VisitResponseModel(visitJson(status: 'ATENDIDO')).toDomain();

  setUp(() => visits = _MockVisits());

  blocTest<VisitDetailBloc, VisitDetailState>(
    'keeps only 4 digits in the code input',
    build: () => VisitDetailBloc(visitsFacadeService: visits),
    seed: () => VisitDetailState(status: Status.success, visit: waiting),
    act: (b) => b.add(const VisitCodeChanged('48a27 9')),
    expect: () => [isA<VisitDetailState>().having((s) => s.code, 'code', '4827').having((s) => s.canSubmitCode, 'can', true)],
  );

  blocTest<VisitDetailBloc, VisitDetailState>(
    'a wrong code shows the message under the input',
    build: () => VisitDetailBloc(visitsFacadeService: visits),
    setUp: () => when(() => visits.confirmCode(1, '1111'))
        .thenThrow(ApiException(422, 'El código no coincide. Pídele al cliente que lo revise.')),
    seed: () => VisitDetailState(status: Status.success, visit: waiting, code: '1111'),
    act: (b) => b.add(const VisitCodeSubmitted()),
    expect: () => [
      isA<VisitDetailState>().having((s) => s.working, 'working', true),
      isA<VisitDetailState>()
          .having((s) => s.codeError, 'codeError', contains('no coincide'))
          .having((s) => s.visit!.isWaiting, 'still waiting', true),
    ],
  );

  blocTest<VisitDetailBloc, VisitDetailState>(
    'the right code starts the visit and then it is attended',
    build: () => VisitDetailBloc(visitsFacadeService: visits),
    setUp: () {
      when(() => visits.confirmCode(1, '4827')).thenAnswer((_) async => attending);
      when(() => visits.complete(1)).thenAnswer((_) async => attended);
    },
    seed: () => VisitDetailState(status: Status.success, visit: waiting, code: '4827'),
    act: (b) async {
      b.add(const VisitCodeSubmitted());
      await Future<void>.delayed(Duration.zero);
      b.add(const VisitCompleted());
    },
    expect: () => [
      isA<VisitDetailState>().having((s) => s.working, 'working', true),
      isA<VisitDetailState>().having((s) => s.visit!.isAttending, 'attending', true).having((s) => s.code, 'code cleared', ''),
      isA<VisitDetailState>().having((s) => s.working, 'working', true),
      isA<VisitDetailState>().having((s) => s.visit!.isAttended, 'attended', true),
    ],
  );

  blocTest<VisitDetailBloc, VisitDetailState>(
    'customer absent',
    build: () => VisitDetailBloc(visitsFacadeService: visits),
    setUp: () => when(() => visits.markAbsent(1))
        .thenAnswer((_) async => VisitResponseModel(visitJson(status: 'AUSENTE')).toDomain()),
    seed: () => VisitDetailState(status: Status.success, visit: waiting),
    act: (b) => b.add(const VisitMarkedAbsent()),
    expect: () => [
      isA<VisitDetailState>().having((s) => s.working, 'working', true),
      isA<VisitDetailState>().having((s) => s.visit!.isAbsent, 'absent', true),
    ],
  );
}
