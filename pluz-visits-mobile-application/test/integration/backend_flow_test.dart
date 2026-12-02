// End to end check against a running backend (seeded demo data).
//
//   cd ../pluz-visits-web-services && mvn spring-boot:run
//   flutter test test/integration --dart-define=API_BASE_URL=http://localhost:8080/api/v1/
//
// Without API_BASE_URL the tests are skipped.
import 'package:flutter_test/flutter_test.dart';
import 'package:pluz_visits/iam/application/iam_facade_service.dart';
import 'package:pluz_visits/injections.dart';
import 'package:pluz_visits/routing/application/routing_facade_service.dart';
import 'package:pluz_visits/scheduling/application/visits_facade_service.dart';
import 'package:pluz_visits/shared/infrastructure/errors/api_exception.dart';
import 'package:pluz_visits/shared/infrastructure/storage/token_storage.dart';
import 'package:pluz_visits/workforce/application/workforce_facade_service.dart';
import 'package:pluz_visits/analytics/application/indicators_facade_service.dart';
import 'package:pluz_visits/analytics/domain/entities/technician_indicators.dart';

const apiBaseUrl = String.fromEnvironment('API_BASE_URL');

void main() {
  final skip = apiBaseUrl.isEmpty ? 'Define API_BASE_URL para correr contra el backend' : null;

  setUpAll(() async {
    if (skip != null) return;
    await setupDependencies(tokenStorage: InMemoryTokenStorage());
  });

  test('a coordinator cannot use the technician app', () async {
    expect(
      () => serviceLocator<IamFacadeService>().signIn(username: 'marco.lara', password: 'Pluz2026!'),
      throwsA(isA<ApiException>().having((e) => e.message, 'message', contains('panel web'))),
    );
  }, skip: skip);

  test('technician signs in, sees his ordered route and visits', () async {
    await serviceLocator<IamFacadeService>().signIn(username: 'carlos.ramos', password: 'Pluz2026!');
    final me = await serviceLocator<WorkforceFacadeService>().me();
    expect(me.fullName, 'Carlos Ramos');
    expect(me.contractorName, 'Contratista Lima 1');

    final route = await serviceLocator<RoutingFacadeService>().todayRoute();
    expect(route.stops, isNotEmpty);
    final orders = route.stops.map((s) => s.order).toList();
    expect(orders, List.generate(orders.length, (i) => i + 1), reason: 'stops come ordered 1..n');
    expect(route.currentStop, isNotNull);

    final visit = await serviceLocator<VisitsFacadeService>().visit(route.stops.first.appointmentId);
    expect(visit.customerName, route.stops.first.customerName);

    final week = await serviceLocator<VisitsFacadeService>().workWeek(DateTime.now());
    expect(week, isNotEmpty);

    final indicators = await serviceLocator<IndicatorsFacadeService>().mine(IndicatorsPeriod.week);
    expect(indicators.goal, 80);
    expect(indicators.week, hasLength(5));
  }, skip: skip);

  test('a wrong visit code is rejected by the API with a readable message', () async {
    final route = await serviceLocator<RoutingFacadeService>().todayRoute();
    final waiting = route.stops.firstWhere((s) => !s.isClosed && !s.isAttending);
    await expectLater(
      serviceLocator<VisitsFacadeService>().confirmCode(waiting.appointmentId, '0000'),
      throwsA(isA<ApiException>().having((e) => e.message, 'message', contains('no coincide'))),
    );
  }, skip: skip);
}
