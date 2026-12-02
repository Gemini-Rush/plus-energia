import 'package:pluz_visits/iam/domain/entities/auth_session.dart';
import 'package:pluz_visits/iam/domain/repositories/auth_repository.dart';
import 'package:pluz_visits/shared/infrastructure/errors/api_exception.dart';
import 'package:pluz_visits/shared/infrastructure/services/auth_status_notifier.dart';
import 'package:pluz_visits/shared/infrastructure/storage/token_storage.dart';

/// Sign in and sign out of the technician.
class IamFacadeService {
  const IamFacadeService({required this.authRepository, required this.tokenStorage, required this.authStatusNotifier});

  final AuthRepository authRepository;
  final TokenStorage tokenStorage;
  final AuthStatusNotifier authStatusNotifier;

  Future<AuthSession> signIn({required String username, required String password}) async {
    final session = await authRepository.signIn(username: username.trim().toLowerCase(), password: password);
    if (!session.isTechnician) {
      throw ApiException(403, 'Esta app es para técnicos. Los coordinadores usan el panel web.');
    }
    await tokenStorage.save(token: session.token, userId: session.userId, fullName: session.fullName);
    authStatusNotifier.onSignInSuccess();
    return session;
  }

  Future<void> signOut() => authStatusNotifier.signOut();
}
