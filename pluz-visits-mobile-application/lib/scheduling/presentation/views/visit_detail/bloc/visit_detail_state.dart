import 'package:pluz_visits/scheduling/domain/entities/visit.dart';
import 'package:pluz_visits/shared/presentation/utils/enums/bloc_status.dart';

class VisitDetailState {
  const VisitDetailState({
    this.status = Status.initial,
    this.visit,
    this.code = '',
    this.codeError,
    this.working = false,
    this.errorMessage,
  });

  final Status status;
  final Visit? visit;
  final String code;

  /// Message under the code input (e.g. the code does not match).
  final String? codeError;
  final bool working;
  final String? errorMessage;

  bool get canSubmitCode => code.length == 4 && !working;

  VisitDetailState copyWith({
    Status? status,
    Visit? visit,
    String? code,
    String? codeError,
    bool clearCodeError = false,
    bool? working,
    String? errorMessage,
    bool clearError = false,
  }) =>
      VisitDetailState(
        status: status ?? this.status,
        visit: visit ?? this.visit,
        code: code ?? this.code,
        codeError: clearCodeError ? null : (codeError ?? this.codeError),
        working: working ?? this.working,
        errorMessage: clearError ? null : (errorMessage ?? this.errorMessage),
      );
}
