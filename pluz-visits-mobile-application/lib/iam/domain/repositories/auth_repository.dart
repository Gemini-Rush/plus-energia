import 'package:pluz_visits/iam/domain/entities/auth_session.dart';

abstract class AuthRepository {
  Future<AuthSession> signIn({required String username, required String password});
}
