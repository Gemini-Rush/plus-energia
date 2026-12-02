import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:go_router/go_router.dart';
import 'package:pluz_visits/analytics/domain/entities/technician_indicators.dart';
import 'package:pluz_visits/analytics/presentation/views/indicators/bloc/indicators_bloc.dart';
import 'package:pluz_visits/analytics/presentation/views/indicators/indicators_screen.dart';
import 'package:pluz_visits/communications/presentation/views/chat/bloc/chat_bloc.dart';
import 'package:pluz_visits/communications/presentation/views/chat/chat_screen.dart';
import 'package:pluz_visits/iam/presentation/views/sign_in_form/bloc/sign_in_bloc.dart';
import 'package:pluz_visits/iam/presentation/views/sign_in_form/pages/sign_in_screen.dart';
import 'package:pluz_visits/injections.dart';
import 'package:pluz_visits/routing/presentation/views/route_map/route_map_screen.dart';
import 'package:pluz_visits/routing/presentation/views/today/bloc/today_bloc.dart';
import 'package:pluz_visits/routing/presentation/views/today/bloc/today_event.dart';
import 'package:pluz_visits/routing/presentation/views/today/today_screen.dart';
import 'package:pluz_visits/scheduling/presentation/views/visit_detail/bloc/visit_detail_bloc.dart';
import 'package:pluz_visits/scheduling/presentation/views/visit_detail/bloc/visit_detail_event.dart';
import 'package:pluz_visits/scheduling/presentation/views/visit_detail/visit_detail_screen.dart';
import 'package:pluz_visits/scheduling/presentation/views/week/bloc/week_bloc.dart';
import 'package:pluz_visits/scheduling/presentation/views/week/week_screen.dart';
import 'package:pluz_visits/shared/infrastructure/services/auth_status_notifier.dart';
import 'package:pluz_visits/shared/presentation/widgets/shell_scaffold.dart';

/// Routes of the technician app. Not signed in -> /ingresar; signed in -> /hoy.
GoRouter buildRouter(AuthStatusNotifier authNotifier) => GoRouter(
      initialLocation: '/hoy',
      refreshListenable: authNotifier,
      redirect: (context, state) {
        final loggedIn = authNotifier.isAuthenticated;
        final onLogin = state.matchedLocation == '/ingresar';
        if (!loggedIn && !onLogin) return '/ingresar';
        if (loggedIn && onLogin) return '/hoy';
        return null;
      },
      routes: [
        GoRoute(
          path: '/ingresar',
          builder: (_, __) => BlocProvider<SignInBloc>(create: (_) => serviceLocator<SignInBloc>(), child: const SignInScreen()),
        ),
        StatefulShellRoute.indexedStack(
          // TodayBloc lives above the tabs: "Hoy" and "Mapa" show the same route.
          builder: (context, state, shell) => BlocProvider<TodayBloc>(
            create: (_) => serviceLocator<TodayBloc>()..add(const TodayStarted()),
            child: ShellScaffold(navigationShell: shell),
          ),
          branches: [
            StatefulShellBranch(routes: [GoRoute(path: '/hoy', builder: (_, __) => const TodayScreen())]),
            StatefulShellBranch(routes: [
              GoRoute(
                path: '/semana',
                builder: (_, __) => BlocProvider<WeekBloc>(
                  create: (_) => serviceLocator<WeekBloc>()..add(const WeekStarted()),
                  child: const WeekScreen(),
                ),
              ),
            ]),
            StatefulShellBranch(routes: [GoRoute(path: '/mapa', builder: (_, __) => const RouteMapScreen())]),
            StatefulShellBranch(routes: [
              GoRoute(
                path: '/indicadores',
                builder: (_, __) => BlocProvider<IndicatorsBloc>(
                  create: (_) => serviceLocator<IndicatorsBloc>()..add(const IndicatorsPeriodSelected(IndicatorsPeriod.day)),
                  child: const IndicatorsScreen(),
                ),
              ),
            ]),
          ],
        ),
        GoRoute(
          path: '/visitas/:id',
          builder: (_, state) => BlocProvider<VisitDetailBloc>(
            create: (_) => serviceLocator<VisitDetailBloc>()..add(VisitDetailStarted(int.parse(state.pathParameters['id']!))),
            child: const VisitDetailScreen(),
          ),
          routes: [
            GoRoute(
              path: 'chat',
              builder: (_, state) => BlocProvider<ChatBloc>(
                create: (_) => serviceLocator<ChatBloc>()..add(ChatStarted(int.parse(state.pathParameters['id']!))),
                child: const ChatScreen(),
              ),
            ),
          ],
        ),
      ],
    );
