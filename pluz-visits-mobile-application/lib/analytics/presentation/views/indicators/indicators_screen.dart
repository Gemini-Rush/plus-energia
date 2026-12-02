import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:pluz_visits/analytics/domain/entities/technician_indicators.dart';
import 'package:pluz_visits/analytics/presentation/views/indicators/bloc/indicators_bloc.dart';
import 'package:pluz_visits/shared/presentation/utils/ui/theme.dart';
import 'package:pluz_visits/shared/presentation/widgets/error_banner.dart';

class IndicatorsScreen extends StatelessWidget {
  const IndicatorsScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        backgroundColor: PluzColors.navy,
        foregroundColor: Colors.white,
        title: const Text('Mis indicadores', style: TextStyle(fontWeight: FontWeight.w700)),
      ),
      body: BlocBuilder<IndicatorsBloc, IndicatorsState>(builder: (context, state) {
        final data = state.data;
        return RefreshIndicator(
          onRefresh: () async => context.read<IndicatorsBloc>().add(IndicatorsPeriodSelected(state.period)),
          child: ListView(padding: const EdgeInsets.all(16), children: [
            SegmentedButton<IndicatorsPeriod>(
              segments: const [
                ButtonSegment(value: IndicatorsPeriod.day, label: Text('Hoy')),
                ButtonSegment(value: IndicatorsPeriod.week, label: Text('Esta semana')),
              ],
              selected: {state.period},
              showSelectedIcon: false,
              onSelectionChanged: (s) => context.read<IndicatorsBloc>().add(IndicatorsPeriodSelected(s.first)),
            ),
            const SizedBox(height: 14),
            if (state.errorMessage != null) ...[ErrorBanner(message: state.errorMessage!), const SizedBox(height: 12)],
            if (data == null)
              const Padding(padding: EdgeInsets.all(40), child: Center(child: CircularProgressIndicator()))
            else ...[
              _PresenceCard(data: data),
              const SizedBox(height: 12),
              GridView.count(
                crossAxisCount: 2,
                shrinkWrap: true,
                physics: const NeverScrollableScrollPhysics(),
                mainAxisSpacing: 10,
                crossAxisSpacing: 10,
                childAspectRatio: 1.9,
                children: [
                  _Kpi(label: 'Atendidos', value: data.attended, fg: PluzColors.attended, bg: PluzColors.attendedBg),
                  _Kpi(label: 'Pendientes', value: data.pending, fg: PluzColors.pending, bg: PluzColors.pendingBg),
                  _Kpi(label: 'Reprogramados', value: data.rescheduled, fg: PluzColors.rescheduled, bg: PluzColors.rescheduledBg),
                  _Kpi(label: 'Ausentes', value: data.absent, fg: PluzColors.absent, bg: PluzColors.absentBg),
                ],
              ),
              const SizedBox(height: 12),
              _WeekBars(week: data.week),
            ],
          ]),
        );
      }),
    );
  }
}

class _PresenceCard extends StatelessWidget {
  const _PresenceCard({required this.data});

  final TechnicianIndicators data;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(color: PluzColors.navy, borderRadius: BorderRadius.circular(20)),
      child: Row(children: [
        SizedBox(
          width: 124,
          height: 124,
          child: CustomPaint(
            painter: _RingPainter(value: (data.presence ?? 0) / 100, goal: data.goal / 100),
            child: Center(
              child: Column(mainAxisSize: MainAxisSize.min, children: [
                Text(data.presence == null ? '—' : '${data.presence} %',
                    style: const TextStyle(color: Colors.white, fontSize: 26, fontWeight: FontWeight.w700)),
                Text('presencia', style: TextStyle(color: Colors.white.withValues(alpha: 0.7), fontSize: 11)),
              ]),
            ),
          ),
        ),
        const SizedBox(width: 16),
        Expanded(
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            const Text('Clientes en casa al llegar', style: TextStyle(color: Colors.white, fontSize: 16, fontWeight: FontWeight.w700)),
            const SizedBox(height: 4),
            Text('Meta: ${data.goal} %. La marca ámbar del aro es la meta.',
                style: TextStyle(color: Colors.white.withValues(alpha: 0.78), fontSize: 13)),
            const SizedBox(height: 10),
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
              decoration: BoxDecoration(color: PluzColors.amber, borderRadius: BorderRadius.circular(8)),
              child: Text(data.goalMessage, style: const TextStyle(color: PluzColors.navy, fontWeight: FontWeight.w700, fontSize: 12.5)),
            ),
          ]),
        ),
      ]),
    );
  }
}

class _RingPainter extends CustomPainter {
  _RingPainter({required this.value, required this.goal});

  final double value;
  final double goal;

  @override
  void paint(Canvas canvas, Size size) {
    final center = size.center(Offset.zero);
    final radius = size.width / 2 - 8;
    final track = Paint()
      ..color = Colors.white.withValues(alpha: 0.16)
      ..style = PaintingStyle.stroke
      ..strokeWidth = 11;
    final arc = Paint()
      ..color = const Color(0xFF8FB0F2)
      ..style = PaintingStyle.stroke
      ..strokeWidth = 11
      ..strokeCap = StrokeCap.round;
    canvas.drawCircle(center, radius, track);
    canvas.drawArc(Rect.fromCircle(center: center, radius: radius), -math.pi / 2, 2 * math.pi * value.clamp(0, 1), false, arc);
    final angle = -math.pi / 2 + 2 * math.pi * goal;
    final tick = Paint()
      ..color = PluzColors.amber
      ..strokeWidth = 4
      ..strokeCap = StrokeCap.round;
    canvas.drawLine(
      center + Offset(math.cos(angle), math.sin(angle)) * (radius - 9),
      center + Offset(math.cos(angle), math.sin(angle)) * (radius + 9),
      tick,
    );
  }

  @override
  bool shouldRepaint(_RingPainter old) => old.value != value || old.goal != goal;
}

class _Kpi extends StatelessWidget {
  const _Kpi({required this.label, required this.value, required this.fg, required this.bg});

  final String label;
  final int value;
  final Color fg;
  final Color bg;

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(color: bg, borderRadius: BorderRadius.circular(16)),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [
          Text(label, style: TextStyle(color: fg, fontWeight: FontWeight.w600)),
          Text('$value', style: const TextStyle(fontSize: 28, fontWeight: FontWeight.w700, color: PluzColors.ink)),
        ]),
      );
}

class _WeekBars extends StatelessWidget {
  const _WeekBars({required this.week});

  final List<DayBar> week;

  @override
  Widget build(BuildContext context) {
    final maxTotal = week.fold<int>(1, (m, d) => math.max(m, d.total));
    const height = 96.0;
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(color: Colors.white, borderRadius: BorderRadius.circular(16)),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        const Text('Cómo vas esta semana', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700)),
        const SizedBox(height: 4),
        const Text('Verde: atendidos. Rojo: ausentes. Gris: por visitar.', style: TextStyle(color: PluzColors.ink3, fontSize: 12.5)),
        const SizedBox(height: 14),
        Row(crossAxisAlignment: CrossAxisAlignment.end, children: [
          for (final d in week)
            Expanded(
              child: Column(children: [
                Text('${d.total}', style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w700)),
                const SizedBox(height: 4),
                Container(
                  width: 30,
                  height: math.max(4, height * d.total / maxTotal),
                  clipBehavior: Clip.antiAlias,
                  decoration: BoxDecoration(color: PluzColors.line, borderRadius: BorderRadius.circular(8)),
                  child: Column(mainAxisAlignment: MainAxisAlignment.end, children: [
                    Container(height: d.total == 0 ? 0 : height * d.absent / maxTotal, color: PluzColors.absent),
                    Container(height: d.total == 0 ? 0 : height * d.attended / maxTotal, color: PluzColors.attended),
                  ]),
                ),
                const SizedBox(height: 6),
                Text(d.today ? '${d.label} (hoy)' : d.label,
                    style: TextStyle(fontSize: 12, fontWeight: d.today ? FontWeight.w700 : FontWeight.w500, color: d.today ? PluzColors.blue : PluzColors.ink3)),
              ]),
            ),
        ]),
      ]),
    );
  }
}
