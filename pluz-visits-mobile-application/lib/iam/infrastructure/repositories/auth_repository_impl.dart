import 'package:pluz_visits/iam/domain/entities/auth_session.dart';
import 'package:pluz_visits/iam/domain/repositories/auth_repository.dart';
import 'package:pluz_visits/iam/infrastructure/data_sources/auth_remote_data_provider.dart';
import 'package:pluz_visits/iam/infrastructure/models/sign_in_request.dart';

class AuthRepositoryImpl implements AuthRepository {
  const AuthRepositoryImpl({required this.authRemoteDataProvider});

  final AuthRemoteDataProvider authRemoteDataProvider;

  @override
  Future<AuthSession> signIn({required String username, required String password}) async {
    final response = await authRemoteDataProvider.signIn(SignInRequest(username: username, password: password));
    return response.toDomain();
  }
}
