import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:pluz_visits/scheduling/application/visits_facade_service.dart';
import 'package:pluz_visits/scheduling/domain/entities/visit.dart';
import 'package:pluz_visits/scheduling/presentation/views/visit_detail/bloc/visit_detail_event.dart';
import 'package:pluz_visits/scheduling/presentation/views/visit_detail/bloc/visit_detail_state.dart';
import 'package:pluz_visits/shared/infrastructure/errors/api_exception.dart';
import 'package:pluz_visits/shared/presentation/utils/enums/bloc_status.dart';

/// Visit on site: the customer gives the code (Atendiendo), then the technician marks it attended,
/// or marks the customer absent when nobody answers.
class VisitDetailBloc extends Bloc<VisitDetailEvent, VisitDetailState> {
  VisitDetailBloc({required this.visitsFacadeService}) : super(const VisitDetailState()) {
    on<VisitDetailStarted>(_onStarted);
    on<VisitCodeChanged>((e, emit) => emit(state.copyWith(code: _digits(e.code), clearCodeError: true)));
    on<VisitCodeSubmitted>(_onCodeSubmitted);
    on<VisitCompleted>((e, emit) => _act(emit, (id) => visitsFacadeService.complete(id)));
    on<VisitMarkedAbsent>((e, emit) => _act(emit, (id) => visitsFacadeService.markAbsent(id)));
  }

  final VisitsFacadeService visitsFacadeService;

  /// Keeps only digits, at most 4.
  static String _digits(String raw) {
    final digits = raw.replaceAll(RegExp(r'\D'), '');
    return digits.length > 4 ? digits.substring(0, 4) : digits;
  }

  Future<void> _onStarted(VisitDetailStarted event, Emitter<VisitDetailState> emit) async {
    emit(state.copyWith(status: Status.loading));
    try {
      emit(state.copyWith(status: Status.success, visit: await visitsFacadeService.visit(event.visitId)));
    } catch (e) {
      emit(state.copyWith(status: Status.failure, errorMessage: errorMessage(e)));
    }
  }

  Future<void> _onCodeSubmitted(VisitCodeSubmitted event, Emitter<VisitDetailState> emit) async {
    final visit = state.visit;
    if (visit == null || !state.canSubmitCode) return;
    emit(state.copyWith(working: true, clearCodeError: true, clearError: true));
    try {
      final updated = await visitsFacadeService.confirmCode(visit.id, state.code);
      emit(state.copyWith(working: false, visit: updated, code: ''));
    } on ApiException catch (e) {
      if (e.isValidation) {
        emit(state.copyWith(working: false, codeError: e.message));
      } else {
        emit(state.copyWith(working: false, errorMessage: e.message));
      }
    } catch (e) {
      emit(state.copyWith(working: false, errorMessage: errorMessage(e)));
    }
  }

  Future<void> _act(Emitter<VisitDetailState> emit, Future<Visit> Function(int id) action) async {
    final visit = state.visit;
    if (visit == null) return;
    emit(state.copyWith(working: true, clearError: true));
    try {
      emit(state.copyWith(working: false, visit: await action(visit.id)));
    } catch (e) {
      emit(state.copyWith(working: false, errorMessage: errorMessage(e)));
    }
  }
}
