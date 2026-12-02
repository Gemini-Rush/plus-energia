import 'dart:convert';
import 'dart:io';

import 'package:http/http.dart' as http;
import 'package:pluz_visits/iam/infrastructure/models/sign_in_request.dart';
import 'package:pluz_visits/iam/infrastructure/models/sign_in_response.dart';
import 'package:pluz_visits/iam/infrastructure/repositories/constants/iam_api_constants.dart';
import 'package:pluz_visits/shared/infrastructure/errors/api_exception.dart';
import 'package:pluz_visits/shared/infrastructure/repositories/constants/api_constants.dart';

class AuthRemoteDataProvider {
  AuthRemoteDataProvider({http.Client? client}) : _client = client ?? http.Client();

  final http.Client _client;

  Future<SignInResponse> signIn(SignInRequest request) async {
    final response = await _client.post(
      ApiConstants.uri(IamApiConstants.signIn),
      headers: {'Content-Type': 'application/json'},
      body: jsonEncode(request.toJson()),
    );
    if (response.statusCode == HttpStatus.ok) {
      return SignInResponse.fromJson(decodeJson(response) as Map<String, dynamic>);
    }
    throw ApiException.fromResponse(response, fallback: 'Usuario o contraseña incorrectos');
  }
}
