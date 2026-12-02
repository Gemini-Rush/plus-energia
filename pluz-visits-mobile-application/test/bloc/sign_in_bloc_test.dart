import 'package:bloc_test/bloc_test.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pluz_visits/iam/application/iam_facade_service.dart';
import 'package:pluz_visits/iam/domain/entities/auth_session.dart';
import 'package:pluz_visits/iam/domain/repositories/auth_repository.dart';
import 'package:pluz_visits/iam/presentation/views/sign_in_form/bloc/sign_in_bloc.dart';
import 'package:pluz_visits/iam/presentation/views/sign_in_form/bloc/sign_in_event.dart';
import 'package:pluz_visits/iam/presentation/views/sign_in_form/bloc/sign_in_state.dart';
import 'package:pluz_visits/shared/infrastructure/services/auth_status_notifier.dart';
import 'package:pluz_visits/shared/infrastructure/storage/token_storage.dart';
import 'package:pluz_visits/shared/presentation/utils/enums/bloc_status.dart';

class _FakeAuthRepository implements AuthRepository {
  _FakeAuthRepository(this.role);

  final String role;

  @override
  Future<AuthSession> signIn({required String username, required String password}) async =>
      AuthSession(userId: 1, username: username, fullName: 'Carlos Ramos', role: role, token: 'jwt');
}

void main() {
  late InMemoryTokenStorage storage;
  late AuthStatusNotifier notifier;

  setUp(() {
    storage = InMemoryTokenStorage();
    notifier = AuthStatusNotifier(tokenStorage: storage);
  });

  SignInBloc build(String role) => SignInBloc(
      iamFacadeService: IamFacadeService(authRepository: _FakeAuthRepository(role), tokenStorage: storage, authStatusNotifier: notifier));

  blocTest<SignInBloc, SignInState>(
    'asks for both fields',
    build: () => build('TECHNICIAN'),
    act: (b) => b.add(const SignInSubmitted(username: '', password: '')),
    expect: () => [isA<SignInState>().having((s) => s.errorMessage, 'msg', 'Escribe tu usuario y tu contraseña.')],
  );

  blocTest<SignInBloc, SignInState>(
    'technician signs in and the session is stored',
    build: () => build('TECHNICIAN'),
    act: (b) => b.add(const SignInSubmitted(username: 'Carlos.Ramos', password: 'x')),
    expect: () => [
      isA<SignInState>().having((s) => s.status, 'status', Status.loading),
      isA<SignInState>().having((s) => s.status, 'status', Status.success),
    ],
    verify: (_) async {
      expect(await storage.readToken(), 'jwt');
      expect(notifier.isAuthenticated, isTrue);
    },
  );

  blocTest<SignInBloc, SignInState>(
    'coordinators are sent to the web panel',
    build: () => build('CONTRACTOR'),
    act: (b) => b.add(const SignInSubmitted(username: 'marco.lara', password: 'x')),
    expect: () => [
      isA<SignInState>().having((s) => s.status, 'status', Status.loading),
      isA<SignInState>().having((s) => s.errorMessage, 'msg', contains('panel web')),
    ],
  );
}
