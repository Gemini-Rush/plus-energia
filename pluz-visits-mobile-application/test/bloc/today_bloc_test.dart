import 'package:bloc_test/bloc_test.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';
import 'package:pluz_visits/routing/application/routing_facade_service.dart';
import 'package:pluz_visits/routing/infrastructure/models/technician_route_model.dart';
import 'package:pluz_visits/routing/presentation/views/today/bloc/today_bloc.dart';
import 'package:pluz_visits/routing/presentation/views/today/bloc/today_event.dart';
import 'package:pluz_visits/routing/presentation/views/today/bloc/today_state.dart';
import 'package:pluz_visits/shared/infrastructure/errors/api_exception.dart';
import 'package:pluz_visits/shared/presentation/utils/enums/bloc_status.dart';
import 'package:pluz_visits/workforce/application/workforce_facade_service.dart';
import 'package:pluz_visits/workforce/infrastructure/models/technician_response_model.dart';

import '../helpers/fixtures.dart';

class _MockRouting extends Mock implements RoutingFacadeService {}

class _MockWorkforce extends Mock implements WorkforceFacadeService {}

void main() {
  late _MockRouting routing;
  late _MockWorkforce workforce;

  setUp(() {
    routing = _MockRouting();
    workforce = _MockWorkforce();
    when(() => workforce.me()).thenAnswer((_) async => TechnicianResponseModel(technicianJson()).toDomain());
    when(() => routing.todayRoute()).thenAnswer((_) async => TechnicianRouteModel(routeJson()).toDomain());
    when(() => routing.todayChanges()).thenAnswer((_) async => []);
  });

  TodayBloc build() => TodayBloc(routingFacadeService: routing, workforceFacadeService: workforce, refreshInterval: null);

  blocTest<TodayBloc, TodayState>(
    'loads profile and ordered route',
    build: build,
    act: (b) => b.add(const TodayStarted()),
    expect: () => [
      isA<TodayState>().having((s) => s.status, 'status', Status.loading),
      isA<TodayState>()
          .having((s) => s.status, 'status', Status.success)
          .having((s) => s.technician!.firstName, 'name', 'Carlos')
          .having((s) => s.nextStop!.customerName, 'next', 'María Quispe')
          .having((s) => s.remainingStops.length, 'rest', 2),
    ],
  );

  blocTest<TodayBloc, TodayState>(
    'starting the route tells which customer was notified',
    build: build,
    setUp: () => when(() => routing.startRoute())
        .thenAnswer((_) async => TechnicianRouteModel(routeJson(started: true)).toDomain()),
    seed: () => const TodayState(status: Status.success),
    act: (b) => b.add(const RouteStartRequested()),
    expect: () => [
      isA<TodayState>().having((s) => s.startingRoute, 'starting', true),
      isA<TodayState>()
          .having((s) => s.route!.started, 'started', true)
          .having((s) => s.notice, 'notice', 'Se avisó a María: vas en camino'),
    ],
  );

  blocTest<TodayBloc, TodayState>(
    'shows the API reason when the route cannot start',
    build: build,
    setUp: () => when(() => routing.startRoute()).thenThrow(ApiException(409, 'No tienes visitas pendientes hoy')),
    act: (b) => b.add(const RouteStartRequested()),
    expect: () => [
      isA<TodayState>().having((s) => s.startingRoute, 'starting', true),
      isA<TodayState>().having((s) => s.errorMessage, 'error', 'No tienes visitas pendientes hoy'),
    ],
  );

  blocTest<TodayBloc, TodayState>(
    'fails with a readable message without connection',
    build: build,
    setUp: () => when(() => workforce.me()).thenThrow(Exception('socket')),
    act: (b) => b.add(const TodayStarted()),
    expect: () => [
      isA<TodayState>().having((s) => s.status, 'status', Status.loading),
      isA<TodayState>().having((s) => s.status, 'status', Status.failure).having((s) => s.errorMessage, 'error', contains('conexión')),
    ],
  );
}
