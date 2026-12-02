/// Signed in user returned by the API.
class AuthSession {
  const AuthSession({required this.userId, required this.username, required this.fullName, required this.role, required this.token});

  final int userId;
  final String username;
  final String fullName;
  final String role;
  final String token;

  bool get isTechnician => role == 'TECHNICIAN';
}
