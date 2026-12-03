import 'dart:async';

import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:pluz_visits/routing/application/routing_facade_service.dart';
import 'package:pluz_visits/routing/presentation/views/today/bloc/today_event.dart';
import 'package:pluz_visits/routing/presentation/views/today/bloc/today_state.dart';
import 'package:pluz_visits/shared/infrastructure/errors/api_exception.dart';
import 'package:pluz_visits/shared/presentation/utils/enums/bloc_status.dart';
import 'package:pluz_visits/workforce/application/workforce_facade_service.dart';

/// Today's route of the technician. Shared by the "Hoy" and "Mapa" tabs and refreshed periodically,
/// so a reschedule or a new assignment from the contractor shows up without touching anything.
class TodayBloc extends Bloc<TodayEvent, TodayState> {
  TodayBloc({
    required this.routingFacadeService,
    required this.workforceFacadeService,
    this.refreshInterval = const Duration(seconds: 30),
  }) : super(const TodayState()) {
    on<TodayStarted>(_onStarted);
    on<TodayRefreshed>(_onRefreshed);
    on<RouteStartRequested>(_onStartRoute);
    on<RouteStopMoved>(_onStopMoved);
    on<TodayNoticeDismissed>((_, emit) => emit(state.copyWith(clearNotice: true)));
  }

  final RoutingFacadeService routingFacadeService;
  final WorkforceFacadeService workforceFacadeService;
  final Duration? refreshInterval;
  Timer? _timer;

  Future<void> _onStarted(TodayStarted event, Emitter<TodayState> emit) async {
    emit(state.copyWith(status: Status.loading, clearError: true));
    try {
      final technician = await workforceFacadeService.me();
      final route = await routingFacadeService.todayRoute();
      final changes = await routingFacadeService.todayChanges();
      emit(state.copyWith(status: Status.success, technician: technician, route: route, changes: changes));
      _timer?.cancel();
      if (refreshInterval != null) {
        _timer = Timer.periodic(refreshInterval!, (_) => add(const TodayRefreshed()));
      }
    } catch (e) {
      emit(state.copyWith(status: Status.failure, errorMessage: errorMessage(e)));
    }
  }

  Future<void> _onRefreshed(TodayRefreshed event, Emitter<TodayState> emit) async {
    if (state.technician == null) {
      add(const TodayStarted());
      return;
    }
    try {
      final route = await routingFacadeService.todayRoute();
      final changes = await routingFacadeService.todayChanges();
      final hadChange = state.latestChange?.createdAt;
      final newChange = changes.isEmpty ? null : changes.first;
      emit(state.copyWith(
        status: Status.success,
        route: route,
        changes: changes,
        clearError: true,
        notice: newChange != null && newChange.createdAt != hadChange && hadChange != null ? 'Ruta actualizada' : null,
      ));
    } catch (_) {
      // Keep showing the last known route; the next refresh will try again.
    }
  }

  Future<void> _onStartRoute(RouteStartRequested event, Emitter<TodayState> emit) async {
    emit(state.copyWith(startingRoute: true, clearError: true));
    try {
      final route = await routingFacadeService.startRoute();
      final notified = route.stops.where((s) => s.onTheWay).map((s) => s.attendeeName.split(' ').first).toList();
      emit(state.copyWith(
        route: route,
        startingRoute: false,
        notice: notified.isEmpty ? 'Ruta iniciada' : 'Se avisó a ${notified.first}: vas en camino',
      ));
    } catch (e) {
      emit(state.copyWith(startingRoute: false, errorMessage: errorMessage(e)));
    }
  }

  /// Shows the new order at once (list and map) and saves it; the server answer brings the new ETAs.
  /// If it cannot be saved, the previous order comes back with the reason.
  Future<void> _onStopMoved(RouteStopMoved event, Emitter<TodayState> emit) async {
    final route = state.route;
    final moved = state.stopsAfterMove(event.oldIndex, event.newIndex);
    if (route == null || moved == null || event.oldIndex == event.newIndex) return;
    emit(state.copyWith(route: route.withStops(moved), clearError: true));
    try {
      final saved = await routingFacadeService.reorderRoute([
        for (final s in moved)
          if (s.isMovable) s.appointmentId,
      ]);
      emit(state.copyWith(route: saved, notice: 'Ruta reordenada'));
    } catch (e) {
      emit(state.copyWith(route: route, errorMessage: errorMessage(e)));
    }
  }

  @override
  Future<void> close() {
    _timer?.cancel();
    return super.close();
  }
}
