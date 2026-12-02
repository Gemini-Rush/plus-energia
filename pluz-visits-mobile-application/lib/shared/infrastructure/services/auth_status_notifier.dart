import 'package:flutter/foundation.dart';
import 'package:pluz_visits/shared/infrastructure/storage/token_storage.dart';

/// Exposes whether the technician is signed in; the router listens to it to redirect.
class AuthStatusNotifier extends ChangeNotifier {
  AuthStatusNotifier({required TokenStorage tokenStorage}) : _tokenStorage = tokenStorage;

  final TokenStorage _tokenStorage;
  bool _isAuthenticated = false;

  bool get isAuthenticated => _isAuthenticated;

  Future<void> initialize() async {
    _isAuthenticated = await _tokenStorage.readToken() != null;
    notifyListeners();
  }

  void onSignInSuccess() {
    _isAuthenticated = true;
    notifyListeners();
  }

  Future<void> signOut() async {
    await _tokenStorage.delete();
    _isAuthenticated = false;
    notifyListeners();
  }
}
