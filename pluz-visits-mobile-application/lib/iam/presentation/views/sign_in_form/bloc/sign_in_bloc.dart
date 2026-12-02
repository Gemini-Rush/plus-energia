import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:pluz_visits/iam/application/iam_facade_service.dart';
import 'package:pluz_visits/iam/presentation/views/sign_in_form/bloc/sign_in_event.dart';
import 'package:pluz_visits/iam/presentation/views/sign_in_form/bloc/sign_in_state.dart';
import 'package:pluz_visits/shared/infrastructure/errors/api_exception.dart';
import 'package:pluz_visits/shared/presentation/utils/enums/bloc_status.dart';

class SignInBloc extends Bloc<SignInEvent, SignInState> {
  SignInBloc({required this.iamFacadeService}) : super(const SignInState()) {
    on<SignInSubmitted>(_onSubmitted);
  }

  final IamFacadeService iamFacadeService;

  Future<void> _onSubmitted(SignInSubmitted event, Emitter<SignInState> emit) async {
    if (event.username.trim().isEmpty || event.password.isEmpty) {
      emit(state.copyWith(status: Status.failure, errorMessage: 'Escribe tu usuario y tu contraseña.'));
      return;
    }
    emit(state.copyWith(status: Status.loading));
    try {
      await iamFacadeService.signIn(username: event.username, password: event.password);
      emit(state.copyWith(status: Status.success));
    } catch (e) {
      emit(state.copyWith(status: Status.failure, errorMessage: errorMessage(e)));
    }
  }
}
