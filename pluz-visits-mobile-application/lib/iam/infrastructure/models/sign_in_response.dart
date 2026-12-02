import 'package:pluz_visits/iam/domain/entities/auth_session.dart';

class SignInResponse {
  const SignInResponse({required this.id, required this.username, required this.fullName, required this.role, required this.token});

  final int id;
  final String username;
  final String fullName;
  final String role;
  final String token;

  factory SignInResponse.fromJson(Map<String, dynamic> json) => SignInResponse(
        id: (json['id'] as num).toInt(),
        username: json['username'] as String,
        fullName: json['fullName'] as String,
        role: json['role'] as String,
        token: json['token'] as String,
      );

  AuthSession toDomain() => AuthSession(userId: id, username: username, fullName: fullName, role: role, token: token);
}
