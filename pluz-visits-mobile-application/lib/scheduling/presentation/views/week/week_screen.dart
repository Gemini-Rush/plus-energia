import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:go_router/go_router.dart';
import 'package:pluz_visits/scheduling/presentation/views/week/bloc/week_bloc.dart';
import 'package:pluz_visits/shared/presentation/utils/enums/bloc_status.dart';
import 'package:pluz_visits/shared/presentation/utils/formatters.dart';
import 'package:pluz_visits/shared/presentation/utils/ui/theme.dart';
import 'package:pluz_visits/shared/presentation/widgets/empty_state.dart';
import 'package:pluz_visits/shared/presentation/widgets/error_banner.dart';
import 'package:pluz_visits/shared/presentation/widgets/status_chip.dart';

class WeekScreen extends StatelessWidget {
  const WeekScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        backgroundColor: PluzColors.navy,
        foregroundColor: Colors.white,
        title: const Text('Mi semana', style: TextStyle(fontWeight: FontWeight.w700)),
      ),
      body: BlocBuilder<WeekBloc, WeekState>(builder: (context, state) {
        if (state.status == Status.loading && state.visits.isEmpty) return const Center(child: CircularProgressIndicator());
        final selected = state.selected;
        final visits = selected == null ? const [] : state.visitsOf(selected);
        final today = isoDate(DateTime.now());
        return RefreshIndicator(
          onRefresh: () async => context.read<WeekBloc>().add(const WeekStarted()),
          child: ListView(padding: const EdgeInsets.all(16), children: [
            if (state.errorMessage != null) ...[ErrorBanner(message: state.errorMessage!), const SizedBox(height: 12)],
            Row(children: [
              for (final day in state.days)
                Expanded(
                  child: Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 3),
                    child: _DayTab(
                      day: day,
                      count: state.visitsOf(day).length,
                      selected: selected != null && isoDate(selected) == isoDate(day),
                      today: isoDate(day) == today,
                      onTap: () => context.read<WeekBloc>().add(WeekDaySelected(day)),
                    ),
                  ),
                ),
            ]),
            const SizedBox(height: 18),
            if (selected != null)
              Text('${isoDate(selected) == today ? 'Hoy, ' : ''}${longDay(selected)}',
                  style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w700)),
            const SizedBox(height: 10),
            if (visits.isEmpty)
              const EmptyState(title: 'Sin visitas este día')
            else
              for (final v in visits)
                Padding(
                  padding: const EdgeInsets.only(bottom: 8),
                  child: Material(
                    color: Colors.white,
                    borderRadius: BorderRadius.circular(14),
                    child: ListTile(
                      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
                      onTap: () => context.push('/visitas/${v.id}'),
                      title: Text(v.customerName, style: const TextStyle(fontWeight: FontWeight.w600)),
                      subtitle: Text('${windowLabel(v.windowStart, v.windowEnd)}\n${v.street}'),
                      isThreeLine: true,
                      trailing: StatusChip(status: v.status, label: v.statusLabel),
                    ),
                  ),
                ),
          ]),
        );
      }),
    );
  }
}

class _DayTab extends StatelessWidget {
  const _DayTab({required this.day, required this.count, required this.selected, required this.today, required this.onTap});

  final DateTime day;
  final int count;
  final bool selected;
  final bool today;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final fg = selected ? Colors.white : PluzColors.ink;
    return Semantics(
      selected: selected,
      button: true,
      label: '${longDay(day)}, $count visitas',
      child: Material(
        color: selected ? PluzColors.blue : Colors.white,
        borderRadius: BorderRadius.circular(14),
        child: InkWell(
          borderRadius: BorderRadius.circular(14),
          onTap: onTap,
          child: Container(
            padding: const EdgeInsets.symmetric(vertical: 10),
            decoration: BoxDecoration(
              borderRadius: BorderRadius.circular(14),
              border: Border.all(color: today && !selected ? PluzColors.amber : Colors.transparent, width: 2),
            ),
            child: Column(children: [
              Text(weekdayShort(day), style: TextStyle(color: fg.withValues(alpha: 0.8), fontSize: 12)),
              Text('${day.day}', style: TextStyle(color: fg, fontSize: 20, fontWeight: FontWeight.w700)),
              Text('$count', style: TextStyle(color: selected ? PluzColors.amber : PluzColors.ink3, fontSize: 12, fontWeight: FontWeight.w700)),
            ]),
          ),
        ),
      ),
    );
  }
}
