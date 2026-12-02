import 'package:flutter_secure_storage/flutter_secure_storage.dart';

/// Stores the session of the technician (bearer token and identity).
abstract class TokenStorage {
  Future<void> save({required String token, required int userId, required String fullName});
  Future<String?> readToken();
  Future<String?> readFullName();
  Future<void> delete();
}

/// Encrypted storage used by the app on the device.
class SecureTokenStorage implements TokenStorage {
  SecureTokenStorage({FlutterSecureStorage? storage}) : _storage = storage ?? const FlutterSecureStorage();

  final FlutterSecureStorage _storage;

  static const _token = 'token';
  static const _userId = 'user_id';
  static const _fullName = 'full_name';

  @override
  Future<void> save({required String token, required int userId, required String fullName}) async {
    await _storage.write(key: _token, value: token);
    await _storage.write(key: _userId, value: '$userId');
    await _storage.write(key: _fullName, value: fullName);
  }

  @override
  Future<String?> readToken() => _storage.read(key: _token);

  @override
  Future<String?> readFullName() => _storage.read(key: _fullName);

  @override
  Future<void> delete() async {
    await _storage.delete(key: _token);
    await _storage.delete(key: _userId);
    await _storage.delete(key: _fullName);
  }
}

/// In-memory storage for tests and for running against the API from plain Dart.
class InMemoryTokenStorage implements TokenStorage {
  String? _token;
  String? _fullName;

  @override
  Future<void> save({required String token, required int userId, required String fullName}) async {
    _token = token;
    _fullName = fullName;
  }

  @override
  Future<String?> readToken() async => _token;

  @override
  Future<String?> readFullName() async => _fullName;

  @override
  Future<void> delete() async {
    _token = null;
    _fullName = null;
  }
}
