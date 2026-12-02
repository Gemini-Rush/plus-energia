import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:pluz_visits/scheduling/application/visits_facade_service.dart';
import 'package:pluz_visits/scheduling/domain/entities/visit.dart';
import 'package:pluz_visits/shared/infrastructure/errors/api_exception.dart';
import 'package:pluz_visits/shared/presentation/utils/enums/bloc_status.dart';
import 'package:pluz_visits/shared/presentation/utils/formatters.dart';

abstract class WeekEvent {
  const WeekEvent();
}

class WeekStarted extends WeekEvent {
  const WeekStarted();
}

class WeekDaySelected extends WeekEvent {
  const WeekDaySelected(this.day);

  final DateTime day;
}

class WeekState {
  const WeekState({this.status = Status.initial, this.days = const [], this.selected, this.visits = const [], this.errorMessage});

  final Status status;

  /// Monday to Friday.
  final List<DateTime> days;
  final DateTime? selected;
  final List<Visit> visits;
  final String? errorMessage;

  List<Visit> visitsOf(DateTime day) =>
      visits.where((v) => v.visitDate != null && isoDate(v.visitDate!) == isoDate(day)).toList();

  WeekState copyWith({Status? status, List<DateTime>? days, DateTime? selected, List<Visit>? visits, String? errorMessage}) =>
      WeekState(
        status: status ?? this.status,
        days: days ?? this.days,
        selected: selected ?? this.selected,
        visits: visits ?? this.visits,
        errorMessage: errorMessage,
      );
}

/// Work week (Monday to Friday) of the technician.
class WeekBloc extends Bloc<WeekEvent, WeekState> {
  WeekBloc({required this.visitsFacadeService, DateTime Function()? clock})
      : _clock = clock ?? DateTime.now,
        super(const WeekState()) {
    on<WeekStarted>(_onStarted);
    on<WeekDaySelected>((e, emit) => emit(state.copyWith(selected: e.day)));
  }

  final VisitsFacadeService visitsFacadeService;
  final DateTime Function() _clock;

  Future<void> _onStarted(WeekStarted event, Emitter<WeekState> emit) async {
    final today = _clock();
    final monday = mondayOf(today);
    final days = List.generate(5, (i) => monday.add(Duration(days: i)));
    final todayDate = DateTime(today.year, today.month, today.day);
    final selected = state.selected ?? (todayDate.weekday <= 5 ? todayDate : days.first);
    emit(state.copyWith(status: Status.loading, days: days, selected: selected));
    try {
      emit(state.copyWith(status: Status.success, visits: await visitsFacadeService.workWeek(today)));
    } catch (e) {
      emit(state.copyWith(status: Status.failure, errorMessage: errorMessage(e)));
    }
  }
}
