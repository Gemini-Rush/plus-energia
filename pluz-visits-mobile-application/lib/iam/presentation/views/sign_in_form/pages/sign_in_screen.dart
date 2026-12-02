import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:pluz_visits/iam/presentation/views/sign_in_form/bloc/sign_in_bloc.dart';
import 'package:pluz_visits/iam/presentation/views/sign_in_form/bloc/sign_in_event.dart';
import 'package:pluz_visits/iam/presentation/views/sign_in_form/bloc/sign_in_state.dart';
import 'package:pluz_visits/shared/presentation/utils/enums/bloc_status.dart';
import 'package:pluz_visits/shared/presentation/utils/ui/theme.dart';
import 'package:pluz_visits/shared/presentation/widgets/error_banner.dart';

class SignInScreen extends StatefulWidget {
  const SignInScreen({super.key});

  @override
  State<SignInScreen> createState() => _SignInScreenState();
}

class _SignInScreenState extends State<SignInScreen> {
  final _username = TextEditingController();
  final _password = TextEditingController();
  bool _obscure = true;

  @override
  void dispose() {
    _username.dispose();
    _password.dispose();
    super.dispose();
  }

  void _submit() {
    FocusScope.of(context).unfocus();
    context.read<SignInBloc>().add(SignInSubmitted(username: _username.text, password: _password.text));
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: PluzColors.navy,
      body: SafeArea(
        bottom: false,
        child: Column(children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(24, 28, 24, 28),
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Row(children: [
                Container(
                  width: 40,
                  height: 40,
                  decoration: BoxDecoration(color: PluzColors.blue, borderRadius: BorderRadius.circular(12)),
                  child: const Icon(Icons.bolt, color: PluzColors.amber, size: 26),
                ),
                const SizedBox(width: 12),
                const Text('Pluz Energía', style: TextStyle(color: Colors.white, fontSize: 18, fontWeight: FontWeight.w700)),
              ]),
              const SizedBox(height: 28),
              const Text('Tu ruta de visitas, en orden y al día.',
                  style: TextStyle(color: Colors.white, fontSize: 26, height: 1.2, fontWeight: FontWeight.w700, letterSpacing: -0.4)),
              const SizedBox(height: 10),
              Text('Ve a quién visitar primero, avisa al cliente que vas en camino y cierra cada visita con su código.',
                  style: TextStyle(color: Colors.white.withValues(alpha: 0.72), fontSize: 15, height: 1.45)),
            ]),
          ),
          Expanded(
            child: Container(
              width: double.infinity,
              decoration: const BoxDecoration(
                color: PluzColors.paper,
                borderRadius: BorderRadius.vertical(top: Radius.circular(28)),
              ),
              child: BlocBuilder<SignInBloc, SignInState>(
                builder: (context, state) {
                  final loading = state.status == Status.loading;
                  return ListView(
                    padding: const EdgeInsets.fromLTRB(24, 28, 24, 24),
                    children: [
                      Text('Ingresa como técnico', style: Theme.of(context).textTheme.headlineSmall),
                      const SizedBox(height: 20),
                      const Text('Usuario', style: TextStyle(fontWeight: FontWeight.w600)),
                      const SizedBox(height: 6),
                      TextField(
                        key: const Key('username'),
                        controller: _username,
                        autocorrect: false,
                        textInputAction: TextInputAction.next,
                        keyboardType: TextInputType.emailAddress,
                        decoration: const InputDecoration(hintText: 'nombre.apellido'),
                      ),
                      const SizedBox(height: 16),
                      const Text('Contraseña', style: TextStyle(fontWeight: FontWeight.w600)),
                      const SizedBox(height: 6),
                      TextField(
                        key: const Key('password'),
                        controller: _password,
                        obscureText: _obscure,
                        onSubmitted: (_) => _submit(),
                        decoration: InputDecoration(
                          suffixIcon: IconButton(
                            tooltip: _obscure ? 'Mostrar contraseña' : 'Ocultar contraseña',
                            icon: Icon(_obscure ? Icons.visibility_outlined : Icons.visibility_off_outlined),
                            onPressed: () => setState(() => _obscure = !_obscure),
                          ),
                        ),
                      ),
                      if (state.status == Status.failure && state.errorMessage != null) ...[
                        const SizedBox(height: 16),
                        ErrorBanner(message: state.errorMessage!),
                      ],
                      const SizedBox(height: 24),
                      FilledButton(
                        key: const Key('sign-in'),
                        onPressed: loading ? null : _submit,
                        child: loading
                            ? const SizedBox(width: 22, height: 22, child: CircularProgressIndicator(strokeWidth: 2.5, color: Colors.white))
                            : const Text('Ingresar'),
                      ),
                      const SizedBox(height: 16),
                      TextButton(
                        onPressed: () {
                          _username.text = 'carlos.ramos';
                          _password.text = 'Pluz2026!';
                        },
                        child: const Text('Usar la cuenta de prueba de Carlos Ramos'),
                      ),
                    ],
                  );
                },
              ),
            ),
          ),
        ]),
      ),
    );
  }
}
