import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';
import 'package:pluz_visits/iam/application/iam_facade_service.dart';
import 'package:pluz_visits/iam/presentation/views/sign_in_form/bloc/sign_in_bloc.dart';
import 'package:pluz_visits/iam/presentation/views/sign_in_form/pages/sign_in_screen.dart';
import 'package:pluz_visits/routing/application/routing_facade_service.dart';
import 'package:pluz_visits/routing/infrastructure/models/technician_route_model.dart';
import 'package:pluz_visits/routing/presentation/views/today/bloc/today_bloc.dart';
import 'package:pluz_visits/routing/presentation/views/today/bloc/today_event.dart';
import 'package:pluz_visits/routing/presentation/views/today/today_screen.dart';
import 'package:pluz_visits/scheduling/application/visits_facade_service.dart';
import 'package:pluz_visits/scheduling/infrastructure/models/visit_response_model.dart';
import 'package:pluz_visits/scheduling/presentation/views/visit_detail/bloc/visit_detail_bloc.dart';
import 'package:pluz_visits/scheduling/presentation/views/visit_detail/bloc/visit_detail_event.dart';
import 'package:pluz_visits/scheduling/presentation/views/visit_detail/visit_detail_screen.dart';
import 'package:pluz_visits/shared/infrastructure/errors/api_exception.dart';
import 'package:pluz_visits/shared/presentation/utils/ui/theme.dart';
import 'package:pluz_visits/workforce/application/workforce_facade_service.dart';
import 'package:pluz_visits/workforce/infrastructure/models/technician_response_model.dart';

import '../helpers/fixtures.dart';

class _MockRouting extends Mock implements RoutingFacadeService {}

class _MockWorkforce extends Mock implements WorkforceFacadeService {}

class _MockVisits extends Mock implements VisitsFacadeService {}

class _MockIam extends Mock implements IamFacadeService {}

Widget _app(Widget child) => MaterialApp(theme: buildPluzTheme(), home: child);

/// Phone-sized surface (360 x 800 logical pixels).
void _phone(WidgetTester tester) {
  tester.view.physicalSize = const Size(1080, 2400);
  tester.view.devicePixelRatio = 3;
  addTearDown(tester.view.reset);
}

void main() {
  testWidgets('Hoy shows the greeting, the next visit and the rest of the route', (tester) async {
    _phone(tester);
    final routing = _MockRouting();
    final workforce = _MockWorkforce();
    when(() => workforce.me()).thenAnswer((_) async => TechnicianResponseModel(technicianJson()).toDomain());
    when(() => routing.todayRoute()).thenAnswer((_) async => TechnicianRouteModel(routeJson()).toDomain());
    when(() => routing.todayChanges()).thenAnswer((_) async => []);
    final bloc = TodayBloc(routingFacadeService: routing, workforceFacadeService: workforce, refreshInterval: null)
      ..add(const TodayStarted());

    await tester.pumpWidget(_app(Scaffold(body: BlocProvider.value(value: bloc, child: const TodayScreen()))));
    await tester.pumpAndSettle();

    expect(find.text('Hola, Carlos'), findsOneWidget);
    expect(find.text('María Quispe'), findsOneWidget);
    expect(find.text('Primera visita del día'), findsOneWidget);
    expect(find.byKey(const Key('start-route')), findsOneWidget);
    expect(find.text('Tu ruta en orden'), findsOneWidget);
    expect(find.text('Rosa Huamán'), findsOneWidget);
    await bloc.close();
  });

  testWidgets('Visit detail: wrong code shows the error, right code enables "Marcar atendido"', (tester) async {
    _phone(tester);
    final visits = _MockVisits();
    when(() => visits.visit(1)).thenAnswer((_) async => VisitResponseModel(visitJson()).toDomain());
    when(() => visits.confirmCode(1, '1111'))
        .thenThrow(ApiException(422, 'El código no coincide. Pídele al cliente que lo revise.'));
    when(() => visits.confirmCode(1, '4827'))
        .thenAnswer((_) async => VisitResponseModel(visitJson(status: 'ATENDIENDO', chatOpen: true)).toDomain());
    final bloc = VisitDetailBloc(visitsFacadeService: visits)..add(const VisitDetailStarted(1));

    await tester.pumpWidget(_app(BlocProvider.value(value: bloc, child: const VisitDetailScreen())));
    await tester.pumpAndSettle();
    expect(find.text('Código de visita'), findsOneWidget);
    expect(find.byKey(const Key('visit-code')), findsOneWidget);

    await tester.enterText(find.byKey(const Key('visit-code')), '1111');
    await tester.tap(find.byKey(const Key('confirm-code')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('code-error')), findsOneWidget);

    await tester.enterText(find.byKey(const Key('visit-code')), '4827');
    await tester.tap(find.byKey(const Key('confirm-code')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('complete')), findsOneWidget);
    expect(find.text('Código confirmado. El cliente está presente.'), findsOneWidget);
    await tester.scrollUntilVisible(find.text('Te recibe Elsa Quispe'), 200);
    expect(find.text('María Quispe'), findsOneWidget);
    await bloc.close();
  });

  testWidgets('Sign in asks for user and password', (tester) async {
    _phone(tester);
    final bloc = SignInBloc(iamFacadeService: _MockIam());
    await tester.pumpWidget(_app(BlocProvider.value(value: bloc, child: const SignInScreen())));
    await tester.tap(find.byKey(const Key('sign-in')));
    await tester.pumpAndSettle();
    expect(find.text('Escribe tu usuario y tu contraseña.'), findsOneWidget);
    await bloc.close();
  });
}
