abstract class SignInEvent {
  const SignInEvent();
}

class SignInSubmitted extends SignInEvent {
  const SignInSubmitted({required this.username, required this.password});

  final String username;
  final String password;
}
