import 'package:pluz_visits/shared/presentation/utils/enums/bloc_status.dart';

class SignInState {
  const SignInState({this.status = Status.initial, this.errorMessage});

  final Status status;
  final String? errorMessage;

  SignInState copyWith({Status? status, String? errorMessage}) =>
      SignInState(status: status ?? this.status, errorMessage: errorMessage);
}
