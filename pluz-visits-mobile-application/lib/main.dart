import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:pluz_visits/injections.dart' as di;
import 'package:pluz_visits/shared/infrastructure/navigation/router.dart';
import 'package:pluz_visits/shared/infrastructure/services/auth_status_notifier.dart';
import 'package:pluz_visits/shared/presentation/utils/ui/theme.dart';

/// Entry point: registers dependencies, restores the session and runs the app.
Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await di.setupDependencies();
  await di.serviceLocator<AuthStatusNotifier>().initialize();
  runApp(const PluzVisitsApp());
}

class PluzVisitsApp extends StatefulWidget {
  const PluzVisitsApp({super.key});

  @override
  State<PluzVisitsApp> createState() => _PluzVisitsAppState();
}

class _PluzVisitsAppState extends State<PluzVisitsApp> {
  late final _router = buildRouter(di.serviceLocator<AuthStatusNotifier>());

  @override
  Widget build(BuildContext context) {
    return MaterialApp.router(
      title: 'Pluz Visitas',
      debugShowCheckedModeBanner: false,
      theme: buildPluzTheme(),
      locale: const Locale('es', 'PE'),
      supportedLocales: const [Locale('es', 'PE'), Locale('es')],
      localizationsDelegates: GlobalMaterialLocalizations.delegates,
      routerConfig: _router,
    );
  }
}
