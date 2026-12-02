import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:pluz_visits/analytics/application/indicators_facade_service.dart';
import 'package:pluz_visits/analytics/domain/entities/technician_indicators.dart';
import 'package:pluz_visits/shared/infrastructure/errors/api_exception.dart';
import 'package:pluz_visits/shared/presentation/utils/enums/bloc_status.dart';

class IndicatorsPeriodSelected {
  const IndicatorsPeriodSelected(this.period);

  final IndicatorsPeriod period;
}

class IndicatorsState {
  const IndicatorsState({this.status = Status.initial, this.period = IndicatorsPeriod.day, this.data, this.errorMessage});

  final Status status;
  final IndicatorsPeriod period;
  final TechnicianIndicators? data;
  final String? errorMessage;
}

class IndicatorsBloc extends Bloc<IndicatorsPeriodSelected, IndicatorsState> {
  IndicatorsBloc({required this.indicatorsFacadeService}) : super(const IndicatorsState()) {
    on<IndicatorsPeriodSelected>(_onSelected);
  }

  final IndicatorsFacadeService indicatorsFacadeService;

  Future<void> _onSelected(IndicatorsPeriodSelected event, Emitter<IndicatorsState> emit) async {
    emit(IndicatorsState(status: Status.loading, period: event.period, data: state.data));
    try {
      emit(IndicatorsState(status: Status.success, period: event.period, data: await indicatorsFacadeService.mine(event.period)));
    } catch (e) {
      emit(IndicatorsState(status: Status.failure, period: event.period, data: state.data, errorMessage: errorMessage(e)));
    }
  }
}
