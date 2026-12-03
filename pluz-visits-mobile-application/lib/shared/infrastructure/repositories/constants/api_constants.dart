import 'package:flutter/foundation.dart';

/// API endpoints configuration.
///
/// Pass `--dart-define=API_BASE_URL=https://tu-api/api/v1/` to point the app to a deployed API.
/// Without it, the Android emulator reaches the host machine at 10.0.2.2 and the rest use localhost.
class ApiConstants {
  static const String _fromEnvironment = String.fromEnvironment('API_BASE_URL');

  static String get baseUrl {
    if (_fromEnvironment.isNotEmpty) {
      return _fromEnvironment.endsWith('/') ? _fromEnvironment : '$_fromEnvironment/';
    }
    if (!kIsWeb && defaultTargetPlatform == TargetPlatform.android) {
      return 'https://plus-energia-production.up.railway.app/api/v1/';
    }
    return 'https://plus-energia-production.up.railway.app/api/v1/';
  }

  static Uri uri(String path, [Map<String, String>? query]) =>
      Uri.parse('$baseUrl$path').replace(queryParameters: query);
}
