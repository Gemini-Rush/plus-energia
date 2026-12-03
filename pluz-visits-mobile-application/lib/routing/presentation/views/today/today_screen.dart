import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:go_router/go_router.dart';
import 'package:pluz_visits/injections.dart';
import 'package:pluz_visits/iam/application/iam_facade_service.dart';
import 'package:pluz_visits/routing/domain/entities/technician_route.dart';
import 'package:pluz_visits/routing/presentation/views/today/bloc/today_bloc.dart';
import 'package:pluz_visits/routing/presentation/views/today/bloc/today_event.dart';
import 'package:pluz_visits/routing/presentation/views/today/bloc/today_state.dart';
import 'package:pluz_visits/routing/presentation/widgets/next_visit_card.dart';
import 'package:pluz_visits/routing/presentation/widgets/route_timeline.dart';
import 'package:pluz_visits/shared/presentation/utils/enums/bloc_status.dart';
import 'package:pluz_visits/shared/presentation/utils/formatters.dart';
import 'package:pluz_visits/shared/presentation/utils/ui/theme.dart';
import 'package:pluz_visits/shared/presentation/widgets/empty_state.dart';
import 'package:pluz_visits/shared/presentation/widgets/error_banner.dart';

class TodayScreen extends StatelessWidget {
  const TodayScreen({super.key});

  Future<void> _openVisit(BuildContext context, int id) async {
    await context.push('/visitas/$id');
    if (context.mounted) context.read<TodayBloc>().add(const TodayRefreshed());
  }

  @override
  Widget build(BuildContext context) {
    return BlocConsumer<TodayBloc, TodayState>(
      listenWhen: (a, b) => b.notice != null && a.notice != b.notice,
      listener: (context, state) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(state.notice!)));
        context.read<TodayBloc>().add(const TodayNoticeDismissed());
      },
      builder: (context, state) {
        if (state.status == Status.loading && state.route == null) {
          return const Center(child: CircularProgressIndicator());
        }
        if (state.route == null) {
          return SafeArea(
            child: Padding(
              padding: const EdgeInsets.all(20),
              child: Center(
                child: ErrorBanner(
                  message: state.errorMessage ?? 'No se pudo cargar tu ruta.',
                  onRetry: () => context.read<TodayBloc>().add(const TodayStarted()),
                ),
              ),
            ),
          );
        }
        final route = state.route!;
        final next = state.nextStop;
        return RefreshIndicator(
          onRefresh: () async => context.read<TodayBloc>().add(const TodayRefreshed()),
          child: CustomScrollView(slivers: [
            SliverToBoxAdapter(child: _Hero(state: state)),
            SliverPadding(
              padding: const EdgeInsets.fromLTRB(16, 16, 16, 24),
              sliver: SliverList.list(children: [
                if (state.errorMessage != null) ...[ErrorBanner(message: state.errorMessage!), const SizedBox(height: 12)],
                if (state.latestChange != null) ...[_ChangeBanner(change: state.latestChange!), const SizedBox(height: 12)],
                if (route.stops.isEmpty)
                  const EmptyState(
                    title: 'No tienes visitas hoy',
                    message: 'Cuando el contratista te asigne una visita, aparecerá aquí en el orden de tu ruta.',
                  )
                else if (next == null)
                  const EmptyState(
                    icon: Icons.task_alt,
                    title: 'Terminaste tu ruta',
                    message: 'Todas tus visitas de hoy están cerradas. Revisa tus indicadores.',
                  )
                else
                  NextVisitCard(stop: next, routeStarted: route.started, onOpen: () => _openVisit(context, next.appointmentId)),
                if (state.remainingStops.isNotEmpty) ...[
                  const SizedBox(height: 20),
                  Row(children: [
                    const Expanded(child: Text('Tu ruta en orden', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700))),
                    Text('${route.closedStops} de ${route.totalStops} cerradas', style: const TextStyle(color: PluzColors.ink3)),
                  ]),
                  const SizedBox(height: 12),
                  RouteTimeline(
                    stops: state.remainingStops,
                    onOpen: (s) => _openVisit(context, s.appointmentId),
                    onReorder: (oldIndex, newIndex) =>
                        context.read<TodayBloc>().add(RouteStopMoved(oldIndex: oldIndex, newIndex: newIndex)),
                  ),
                  if (state.movableStops.length > 1)
                    const Padding(
                      padding: EdgeInsets.only(top: 2),
                      child: Text('Mantén presionada una visita y arrástrala para cambiar el orden.',
                          style: TextStyle(color: PluzColors.ink3, fontSize: 12)),
                    ),
                ],
              ]),
            ),
          ]),
        );
      },
    );
  }
}

class _Hero extends StatelessWidget {
  const _Hero({required this.state});

  final TodayState state;

  @override
  Widget build(BuildContext context) {
    final technician = state.technician;
    final route = state.route!;
    return Container(
      color: PluzColors.navy,
      padding: EdgeInsets.fromLTRB(16, MediaQuery.of(context).padding.top + 14, 16, 20),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(children: [
          CircleAvatar(
            radius: 22,
            backgroundColor: Colors.white.withValues(alpha: 0.14),
            child: Text(technician?.initials ?? '', style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w700)),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text('${shortDate(route.date)}, ${technician?.contractorName ?? ''}',
                  style: TextStyle(color: Colors.white.withValues(alpha: 0.7), fontSize: 12.5)),
              Text('Hola, ${technician?.firstName ?? ''}',
                  style: const TextStyle(color: Colors.white, fontSize: 21, fontWeight: FontWeight.w700)),
            ]),
          ),
          if (technician != null)
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
              decoration: BoxDecoration(color: Colors.white.withValues(alpha: 0.12), borderRadius: BorderRadius.circular(8)),
              child: Text(technician.zoneLabel, style: const TextStyle(color: Colors.white, fontSize: 12, fontWeight: FontWeight.w600)),
            ),
          PopupMenuButton<String>(
            tooltip: 'Opciones',
            icon: const Icon(Icons.more_vert, color: Colors.white),
            onSelected: (_) => serviceLocator<IamFacadeService>().signOut(),
            itemBuilder: (_) => const [PopupMenuItem(value: 'out', child: Text('Cerrar sesión'))],
          ),
        ]),
        const SizedBox(height: 18),
        Row(crossAxisAlignment: CrossAxisAlignment.baseline, textBaseline: TextBaseline.alphabetic, children: [
          Text('${route.pendingStops}',
              style: const TextStyle(color: Colors.white, fontSize: 44, fontWeight: FontWeight.w700, letterSpacing: -1)),
          const SizedBox(width: 8),
          Text(route.pendingStops == 1 ? 'visita por hacer' : 'visitas por hacer',
              style: const TextStyle(color: Colors.white, fontSize: 16, fontWeight: FontWeight.w600)),
        ]),
        const SizedBox(height: 14),
        _RouteAction(state: state),
      ]),
    );
  }
}

class _RouteAction extends StatelessWidget {
  const _RouteAction({required this.state});

  final TodayState state;

  @override
  Widget build(BuildContext context) {
    final route = state.route!;
    if (route.stops.isEmpty) return const SizedBox.shrink();
    if (route.finished) return const _Pill(text: 'Ruta terminada', dot: Color(0xFF86EFAC));
    if (route.started) return _Pill(text: 'En ruta desde las ${instantTime(route.startedAt)}', dot: const Color(0xFF5EEAD4));
    return FilledButton.icon(
      key: const Key('start-route'),
      style: FilledButton.styleFrom(backgroundColor: PluzColors.amber, foregroundColor: PluzColors.navy),
      onPressed: state.startingRoute ? null : () => context.read<TodayBloc>().add(const RouteStartRequested()),
      icon: state.startingRoute
          ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2.5, color: PluzColors.navy))
          : const Icon(Icons.route),
      label: const Text('Iniciar ruta'),
    );
  }
}

class _Pill extends StatelessWidget {
  const _Pill({required this.text, required this.dot});

  final String text;
  final Color dot;

  @override
  Widget build(BuildContext context) => Container(
        height: 48,
        decoration: BoxDecoration(color: Colors.white.withValues(alpha: 0.1), borderRadius: BorderRadius.circular(14)),
        alignment: Alignment.center,
        child: Row(mainAxisSize: MainAxisSize.min, children: [
          Container(width: 9, height: 9, decoration: BoxDecoration(color: dot, shape: BoxShape.circle)),
          const SizedBox(width: 10),
          Text(text, style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w600, fontSize: 15)),
        ]),
      );
}

class _ChangeBanner extends StatelessWidget {
  const _ChangeBanner({required this.change});

  final RouteChange change;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.fromLTRB(12, 10, 6, 10),
      decoration: BoxDecoration(
        color: PluzColors.blueSoft,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: const Color(0xFFB9CDF2)),
      ),
      child: Row(children: [
        const Icon(Icons.sync_alt, color: PluzColors.blue, size: 20),
        const SizedBox(width: 10),
        Expanded(
          child: Text('Ruta actualizada: ${change.message}',
              style: const TextStyle(color: PluzColors.blue, fontWeight: FontWeight.w600, fontSize: 13)),
        ),
        TextButton(onPressed: () => context.go('/mapa'), child: const Text('Ver mapa')),
      ]),
    );
  }
}
