import 'package:http/http.dart' as http;
import 'package:pluz_visits/shared/infrastructure/services/auth_status_notifier.dart';
import 'package:pluz_visits/shared/infrastructure/storage/token_storage.dart';

/// HTTP client that adds the bearer token and signs out when the API answers 401.
class AuthHttpClient extends http.BaseClient {
  AuthHttpClient({required this.tokenStorage, required this.authStatusNotifier, http.Client? inner})
      : _inner = inner ?? http.Client();

  final TokenStorage tokenStorage;
  final AuthStatusNotifier authStatusNotifier;
  final http.Client _inner;

  @override
  Future<http.StreamedResponse> send(http.BaseRequest request) async {
    final token = await tokenStorage.readToken();
    if (token != null) request.headers['Authorization'] = 'Bearer $token';
    request.headers.putIfAbsent('Accept', () => 'application/json');
    final response = await _inner.send(request);
    if (response.statusCode == 401 && token != null) await authStatusNotifier.signOut();
    return response;
  }
}
