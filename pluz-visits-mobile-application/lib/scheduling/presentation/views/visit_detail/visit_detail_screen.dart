import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:go_router/go_router.dart';
import 'package:pluz_visits/scheduling/domain/entities/visit.dart';
import 'package:pluz_visits/scheduling/presentation/views/visit_detail/bloc/visit_detail_bloc.dart';
import 'package:pluz_visits/scheduling/presentation/views/visit_detail/bloc/visit_detail_event.dart';
import 'package:pluz_visits/scheduling/presentation/views/visit_detail/bloc/visit_detail_state.dart';
import 'package:pluz_visits/shared/presentation/utils/enums/bloc_status.dart';
import 'package:pluz_visits/shared/presentation/utils/formatters.dart';
import 'package:pluz_visits/shared/presentation/utils/navigation_launcher.dart';
import 'package:pluz_visits/shared/presentation/utils/ui/theme.dart';
import 'package:pluz_visits/shared/presentation/widgets/error_banner.dart';
import 'package:pluz_visits/shared/presentation/widgets/status_chip.dart';

class VisitDetailScreen extends StatelessWidget {
  const VisitDetailScreen({super.key});

  Future<void> _confirmAbsent(BuildContext context) async {
    final bloc = context.read<VisitDetailBloc>();
    final ok = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: const Text('¿Nadie atendió?'),
        content: const Text('Se marcará cliente ausente y el asistente le escribirá para reprogramar. No se puede deshacer.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(dialogContext, false), child: const Text('Cancelar')),
          FilledButton(
            style: FilledButton.styleFrom(backgroundColor: PluzColors.absent, minimumSize: const Size(0, 44)),
            onPressed: () => Navigator.pop(dialogContext, true),
            child: const Text('Marcar ausente'),
          ),
        ],
      ),
    );
    if (ok == true) bloc.add(const VisitMarkedAbsent());
  }

  @override
  Widget build(BuildContext context) {
    return BlocBuilder<VisitDetailBloc, VisitDetailState>(builder: (context, state) {
      final visit = state.visit;
      return Scaffold(
        appBar: AppBar(
          backgroundColor: PluzColors.navy,
          foregroundColor: Colors.white,
          title: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            const Text('Detalle de la visita', style: TextStyle(fontSize: 18, fontWeight: FontWeight.w700)),
            if (visit != null)
              Text(
                '${visit.visitDate == null ? '' : shortDate(visit.visitDate!)}, ${windowLabel(visit.windowStart, visit.windowEnd)}',
                style: TextStyle(fontSize: 12.5, color: Colors.white.withValues(alpha: 0.75)),
              ),
          ]),
        ),
        body: switch (state.status) {
          Status.initial || Status.loading when visit == null => const Center(child: CircularProgressIndicator()),
          Status.failure when visit == null => Padding(
              padding: const EdgeInsets.all(16),
              child: ErrorBanner(message: state.errorMessage ?? 'No se pudo abrir la visita.'),
            ),
          _ => _content(context, state, visit!),
        },
      );
    });
  }

  Widget _content(BuildContext context, VisitDetailState state, Visit visit) {
    return ListView(padding: const EdgeInsets.fromLTRB(16, 16, 16, 32), children: [
              _ProgressSteps(visit: visit),
              const SizedBox(height: 14),
              if (state.errorMessage != null) ...[ErrorBanner(message: state.errorMessage!), const SizedBox(height: 12)],
              _CodeCard(state: state),
              const SizedBox(height: 12),
              Row(children: [
                Expanded(
                  child: OutlinedButton.icon(
                    key: const Key('open-chat'),
                    onPressed: visit.chatOpen ? () => context.push('/visitas/${visit.id}/chat') : null,
                    icon: const Icon(Icons.chat_bubble_outline),
                    label: const Text('Chat'),
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: OutlinedButton.icon(
                    onPressed: visit.isClosed ? null : () => openDirections(visit.latitude, visit.longitude),
                    icon: const Icon(Icons.navigation_outlined),
                    label: const Text('Cómo llegar'),
                  ),
                ),
              ]),
              if (!visit.chatOpen && !visit.isClosed)
                const Padding(
                  padding: EdgeInsets.only(top: 6),
                  child: Text('El chat se abre cuando el cliente recibe el aviso de que vas en camino.',
                      style: TextStyle(color: PluzColors.ink3, fontSize: 12.5)),
                ),
              if (visit.canMarkAbsent) ...[
                const SizedBox(height: 10),
                OutlinedButton.icon(
                  key: const Key('absent'),
                  style: OutlinedButton.styleFrom(
                    foregroundColor: PluzColors.absent,
                    side: const BorderSide(color: PluzColors.absentBg, width: 1.5),
                  ),
                  onPressed: state.working ? null : () => _confirmAbsent(context),
                  icon: const Icon(Icons.person_off_outlined),
                  label: const Text('Cliente ausente'),
                ),
              ],
              const SizedBox(height: 16),
              _CustomerCard(visit: visit),
              const SizedBox(height: 12),
              _PhotosCard(visit: visit),
            ]);
  }
}

class _ProgressSteps extends StatelessWidget {
  const _ProgressSteps({required this.visit});

  final Visit visit;

  @override
  Widget build(BuildContext context) {
    final steps = [
      ('Por visitar', visit.isWaiting ? 1 : 2),
      ('Atendiendo', visit.isAttending ? 1 : (visit.isAttended ? 2 : 0)),
      (visit.isAbsent ? 'Cliente ausente' : 'Atendido', visit.isAttended ? 2 : (visit.isAbsent ? 3 : 0)),
    ];
    return Container(
      padding: const EdgeInsets.symmetric(vertical: 12, horizontal: 8),
      decoration: BoxDecoration(color: Colors.white, borderRadius: BorderRadius.circular(16)),
      child: Row(children: [
        for (var i = 0; i < steps.length; i++) ...[
          Expanded(
            child: Column(children: [
              _Dot(index: i + 1, state: steps[i].$2),
              const SizedBox(height: 6),
              Text(steps[i].$1, textAlign: TextAlign.center, style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w600)),
            ]),
          ),
        ],
      ]),
    );
  }
}

/// state: 0 todo, 1 current, 2 done, 3 absent.
class _Dot extends StatelessWidget {
  const _Dot({required this.index, required this.state});

  final int index;
  final int state;

  @override
  Widget build(BuildContext context) {
    final bg = [PluzColors.line2, PluzColors.blue, PluzColors.attended, PluzColors.absent][state];
    final child = switch (state) {
      2 => const Icon(Icons.check, color: Colors.white, size: 18),
      3 => const Icon(Icons.close, color: Colors.white, size: 18),
      _ => Text('$index', style: TextStyle(color: state == 1 ? Colors.white : PluzColors.ink3, fontWeight: FontWeight.w700)),
    };
    return Container(width: 32, height: 32, alignment: Alignment.center, decoration: BoxDecoration(color: bg, shape: BoxShape.circle), child: child);
  }
}

/// The 4 digit code proves the customer was at home. It is the core of the presence indicator.
class _CodeCard extends StatelessWidget {
  const _CodeCard({required this.state});

  final VisitDetailState state;

  @override
  Widget build(BuildContext context) {
    final visit = state.visit!;
    final bloc = context.read<VisitDetailBloc>();
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(color: PluzColors.navy, borderRadius: BorderRadius.circular(20)),
      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        const Text('Código de visita', style: TextStyle(color: Colors.white, fontSize: 16, fontWeight: FontWeight.w700)),
        const SizedBox(height: 8),
        if (visit.isWaiting) ...[
          Text('Pídele al cliente los 4 dígitos que recibió por WhatsApp y escríbelos aquí.',
              style: TextStyle(color: Colors.white.withValues(alpha: 0.8))),
          const SizedBox(height: 12),
          TextField(
            key: const Key('visit-code'),
            keyboardType: TextInputType.number,
            textAlign: TextAlign.center,
            maxLength: 4,
            inputFormatters: [FilteringTextInputFormatter.digitsOnly],
            onChanged: (v) => bloc.add(VisitCodeChanged(v)),
            onSubmitted: (_) => bloc.add(const VisitCodeSubmitted()),
            style: const TextStyle(color: PluzColors.amber, fontSize: 34, fontWeight: FontWeight.w700, letterSpacing: 16),
            decoration: InputDecoration(
              counterText: '',
              hintText: '0000',
              hintStyle: TextStyle(color: Colors.white.withValues(alpha: 0.2), letterSpacing: 16),
              fillColor: const Color(0xFF0A1430),
              enabledBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(14), borderSide: const BorderSide(color: PluzColors.amber, width: 2)),
              focusedBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(14), borderSide: const BorderSide(color: PluzColors.amber, width: 2.5)),
            ),
          ),
          if (state.codeError != null) ...[
            const SizedBox(height: 8),
            Container(
              padding: const EdgeInsets.all(10),
              decoration: BoxDecoration(color: PluzColors.absentBg, borderRadius: BorderRadius.circular(10)),
              child: Text(state.codeError!, key: const Key('code-error'),
                  style: const TextStyle(color: PluzColors.absent, fontWeight: FontWeight.w600)),
            ),
          ],
          const SizedBox(height: 12),
          FilledButton(
            key: const Key('confirm-code'),
            style: FilledButton.styleFrom(backgroundColor: PluzColors.amber, foregroundColor: PluzColors.navy),
            onPressed: state.canSubmitCode ? () => bloc.add(const VisitCodeSubmitted()) : null,
            child: state.working ? const SizedBox(width: 20, height: 20, child: CircularProgressIndicator(strokeWidth: 2.5)) : const Text('Confirmar código'),
          ),
        ] else if (visit.isAttending) ...[
          const _Note(text: 'Código confirmado. El cliente está presente.', color: Color(0xFF5EEAD4)),
          const SizedBox(height: 12),
          FilledButton(
            key: const Key('complete'),
            style: FilledButton.styleFrom(backgroundColor: PluzColors.amber, foregroundColor: PluzColors.navy),
            onPressed: state.working ? null : () => bloc.add(const VisitCompleted()),
            child: const Text('Marcar atendido'),
          ),
        ] else if (visit.isAttended)
          const _Note(text: 'Visita atendida. El chat se cerró y el cliente recibió la confirmación.', color: Color(0xFF86EFAC))
        else if (visit.isAbsent)
          const _Note(text: 'Cliente ausente. El asistente le escribirá para reprogramar.', color: Color(0xFFFCA5A5))
        else
          _Note(text: 'Esta visita está ${visit.statusLabel.toLowerCase()}.', color: Colors.white70),
      ]),
    );
  }
}

class _Note extends StatelessWidget {
  const _Note({required this.text, required this.color});

  final String text;
  final Color color;

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(color: color.withValues(alpha: 0.16), borderRadius: BorderRadius.circular(12)),
        child: Text(text, style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w600)),
      );
}

class _CustomerCard extends StatelessWidget {
  const _CustomerCard({required this.visit});

  final Visit visit;

  @override
  Widget build(BuildContext context) {
    return _Section(children: [
      Row(children: [
        Expanded(child: Text(visit.customerName, style: const TextStyle(fontSize: 17, fontWeight: FontWeight.w700))),
        StatusChip(status: visit.status, label: visit.statusLabel),
      ]),
      if (visit.hasDifferentAttendee)
        Text('Te recibe ${visit.attendeeName}', style: const TextStyle(color: PluzColors.ink2, fontWeight: FontWeight.w600)),
      const SizedBox(height: 6),
      _Line(icon: Icons.place_outlined, text: [visit.street, if (visit.district != null) visit.district!].join(', ')),
      if (visit.reference != null) _Line(icon: Icons.info_outline, text: 'Referencia: ${visit.reference}'),
      _Line(icon: Icons.translate, text: 'Atender en ${visit.languageLabel.toLowerCase()}'),
      _Line(icon: Icons.tag, text: 'Solicitud ${visit.requestNumber}'),
    ]);
  }
}

class _PhotosCard extends StatelessWidget {
  const _PhotosCard({required this.visit});

  final Visit visit;

  @override
  Widget build(BuildContext context) {
    return _Section(children: [
      const Text('Fotos y guía', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700)),
      const SizedBox(height: 10),
      Row(children: [
        Expanded(child: _PhotoSlot(label: 'Fachada', photo: visit.photo('FACHADA'))),
        const SizedBox(width: 10),
        Expanded(child: _PhotoSlot(label: 'Lugar del medidor', photo: visit.photo('MEDIDOR'))),
      ]),
      const SizedBox(height: 12),
      const Text('Cajuela monofásica 37 cm, trifásica 47 cm. Altura 1 m, o 1.2 m si no hay vereda.', style: TextStyle(fontSize: 13.5)),
      const Text('Medidas por validar con Pluz.', style: TextStyle(color: PluzColors.pending, fontSize: 12.5)),
    ]);
  }
}

class _PhotoSlot extends StatelessWidget {
  const _PhotoSlot({required this.label, required this.photo});

  final String label;
  final PhotoEvidence? photo;

  @override
  Widget build(BuildContext context) {
    final ok = photo != null;
    return Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
      Container(
        height: 84,
        width: double.infinity,
        clipBehavior: Clip.antiAlias,
        decoration: BoxDecoration(
          color: ok ? PluzColors.attendedBg : Colors.white,
          borderRadius: BorderRadius.circular(12),
          border: Border.all(color: ok ? Colors.transparent : PluzColors.line, width: 1.5),
        ),
        child: ok && photo!.url != null
            ? Image.network(photo!.url!, fit: BoxFit.cover, errorBuilder: (_, __, ___) => const Icon(Icons.image_outlined))
            : Icon(ok ? Icons.photo_outlined : Icons.no_photography_outlined, color: ok ? PluzColors.attended : PluzColors.ink3, size: 30),
      ),
      const SizedBox(height: 6),
      Text(label, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 13)),
      Text(ok ? 'Revisada por IA' : 'Falta, pídela en la visita',
          style: TextStyle(color: ok ? PluzColors.attended : PluzColors.pending, fontSize: 12, fontWeight: FontWeight.w600)),
    ]);
  }
}

class _Section extends StatelessWidget {
  const _Section({required this.children});

  final List<Widget> children;

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.all(16),
        decoration: BoxDecoration(color: Colors.white, borderRadius: BorderRadius.circular(16)),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: children),
      );
}

class _Line extends StatelessWidget {
  const _Line({required this.icon, required this.text});

  final IconData icon;
  final String text;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.only(top: 6),
        child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Icon(icon, size: 18, color: PluzColors.ink3),
          const SizedBox(width: 8),
          Expanded(child: Text(text, style: const TextStyle(color: PluzColors.ink2))),
        ]),
      );
}
