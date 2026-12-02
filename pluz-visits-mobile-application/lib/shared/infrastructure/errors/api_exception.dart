import 'dart:convert';

import 'package:http/http.dart' as http;

/// Error answered by the API. [message] is already written for the technician.
class ApiException implements Exception {
  ApiException(this.statusCode, this.message);

  final int statusCode;
  final String message;

  bool get isConflict => statusCode == 409;
  bool get isValidation => statusCode == 422 || statusCode == 400;

  factory ApiException.fromResponse(http.Response response, {String fallback = 'No se pudo completar la acción.'}) {
    String message = fallback;
    try {
      final body = jsonDecode(utf8.decode(response.bodyBytes));
      if (body is Map<String, dynamic> && body['message'] is String && (body['message'] as String).isNotEmpty) {
        message = body['message'] as String;
      }
    } catch (_) {
      // body was not JSON
    }
    if (response.statusCode == 401 && message == fallback) message = 'Tu sesión venció. Vuelve a ingresar.';
    return ApiException(response.statusCode, message);
  }

  @override
  String toString() => message;
}

/// Turns any error into a short sentence for the UI.
String errorMessage(Object error, [String fallback = 'No hay conexión con el servidor. Inténtalo de nuevo.']) {
  if (error is ApiException) return error.message;
  return fallback;
}

/// Decodes a JSON body as UTF-8 (the API answers in Spanish with accents).
dynamic decodeJson(http.Response response) => jsonDecode(utf8.decode(response.bodyBytes));
