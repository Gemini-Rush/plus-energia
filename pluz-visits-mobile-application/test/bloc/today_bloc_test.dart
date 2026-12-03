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

  List<int> ids(TodayState s) => s.route!.stops.map((x) => x.appointmentId).toList();

  blocTest<TodayBloc, TodayState>(
    'dragging a stop shows the new order at once and saves it',
    build: build,
    setUp: () => when(() => routing.reorderRoute(any())).thenAnswer((_) async => TechnicianRouteModel(routeJson(stops: [
          stopJson(1, 1, 'María Quispe', 'CONFIRMADO', current: true),
          stopJson(3, 2, 'Pedro Mamani', 'CONFIRMADO'),
          stopJson(2, 3, 'Rosa Huamán', 'CONFIRMADO'),
        ])).toDomain()),
    seed: () => TodayState(status: Status.success, route: TechnicianRouteModel(routeJson()).toDomain()),
    act: (b) => b.add(const RouteStopMoved(oldIndex: 0, newIndex: 1)),
    expect: () => [
      isA<TodayState>()
          .having(ids, 'ids', [1, 3, 2])
          .having((s) => s.route!.stops.map((x) => x.order).toList(), 'numbers', [1, 2, 3]),
      isA<TodayState>().having(ids, 'ids', [1, 3, 2]).having((s) => s.notice, 'notice', 'Ruta reordenada'),
    ],
    verify: (_) => verify(() => routing.reorderRoute([1, 3, 2])).called(1),
  );

  blocTest<TodayBloc, TodayState>(
    'when the new order cannot be saved the previous order comes back with the reason',
    build: build,
    setUp: () => when(() => routing.reorderRoute(any())).thenThrow(ApiException(422, 'Solo puedes ordenar visitas pendientes')),
    seed: () => TodayState(status: Status.success, route: TechnicianRouteModel(routeJson()).toDomain()),
    act: (b) => b.add(const RouteStopMoved(oldIndex: 0, newIndex: 1)),
    expect: () => [
      isA<TodayState>().having(ids, 'ids', [1, 3, 2]),
      isA<TodayState>().having(ids, 'ids', [1, 2, 3]).having((s) => s.errorMessage, 'error', 'Solo puedes ordenar visitas pendientes'),
    ],
  );

  test('closed stops and the featured one keep their place when others are dragged', () {
    final state = TodayState(
        status: Status.success,
        route: TechnicianRouteModel(routeJson(stops: [
          stopJson(9, 1, 'Manuel', 'ATENDIDO'),
          stopJson(1, 2, 'María Quispe', 'CONFIRMADO', current: true),
          stopJson(2, 3, 'Rosa Huamán', 'CONFIRMADO'),
          stopJson(3, 4, 'Pedro Mamani', 'CONFIRMADO'),
        ], currentId: 1))
            .toDomain());
    expect(state.movableStops.map((s) => s.appointmentId), [2, 3]);
    final moved = state.stopsAfterMove(1, 0)!;
    expect(moved.map((s) => s.appointmentId), [9, 1, 3, 2]);
    expect(moved.map((s) => s.order), [1, 2, 3, 4]);
    expect(state.stopsAfterMove(0, 5), isNull);
  });
}
