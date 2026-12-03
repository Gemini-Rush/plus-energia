import 'dart:convert';

import 'package:http/http.dart' as http;
import 'package:pluz_visits/shared/infrastructure/errors/api_exception.dart';
import 'package:pluz_visits/shared/infrastructure/repositories/constants/api_constants.dart';

/// Thin JSON client over [http.Client] (normally the [AuthHttpClient]). Non 2xx answers become [ApiException].
class ApiClient {
  ApiClient({required http.Client client}) : _client = client;

  final http.Client _client;
  static const _json = {'Content-Type': 'application/json'};

  Future<dynamic> get(String path, {Map<String, String>? query}) async =>
      _handle(await _client.get(ApiConstants.uri(path, query)));

  Future<dynamic> post(String path, {Object? body}) async => _handle(
      await _client.post(ApiConstants.uri(path), headers: _json, body: body == null ? null : jsonEncode(body)));

  Future<dynamic> put(String path, {Object? body}) async => _handle(
      await _client.put(ApiConstants.uri(path), headers: _json, body: body == null ? null : jsonEncode(body)));

  dynamic _handle(http.Response response) {
    if (response.statusCode >= 200 && response.statusCode < 300) {
      return response.bodyBytes.isEmpty ? null : decodeJson(response);
    }
    throw ApiException.fromResponse(response);
  }
}
