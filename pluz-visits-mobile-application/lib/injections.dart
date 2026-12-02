import 'package:get_it/get_it.dart';
import 'package:http/http.dart' as http;
import 'package:pluz_visits/analytics/application/indicators_facade_service.dart';
import 'package:pluz_visits/analytics/domain/repositories/indicators_repository.dart';
import 'package:pluz_visits/analytics/infrastructure/data_sources/indicators_remote_data_provider.dart';
import 'package:pluz_visits/analytics/infrastructure/repositories/indicators_repository_impl.dart';
import 'package:pluz_visits/analytics/presentation/views/indicators/bloc/indicators_bloc.dart';
import 'package:pluz_visits/communications/application/chat_facade_service.dart';
import 'package:pluz_visits/communications/domain/repositories/conversation_repository.dart';
import 'package:pluz_visits/communications/infrastructure/data_sources/conversation_remote_data_provider.dart';
import 'package:pluz_visits/communications/infrastructure/repositories/conversation_repository_impl.dart';
import 'package:pluz_visits/communications/presentation/views/chat/bloc/chat_bloc.dart';
import 'package:pluz_visits/iam/application/iam_facade_service.dart';
import 'package:pluz_visits/iam/domain/repositories/auth_repository.dart';
import 'package:pluz_visits/iam/infrastructure/data_sources/auth_remote_data_provider.dart';
import 'package:pluz_visits/iam/infrastructure/interceptor/auth_http_client.dart';
import 'package:pluz_visits/iam/infrastructure/repositories/auth_repository_impl.dart';
import 'package:pluz_visits/iam/presentation/views/sign_in_form/bloc/sign_in_bloc.dart';
import 'package:pluz_visits/routing/application/routing_facade_service.dart';
import 'package:pluz_visits/routing/domain/repositories/route_repository.dart';
import 'package:pluz_visits/routing/infrastructure/data_sources/route_remote_data_provider.dart';
import 'package:pluz_visits/routing/infrastructure/repositories/route_repository_impl.dart';
import 'package:pluz_visits/routing/presentation/views/today/bloc/today_bloc.dart';
import 'package:pluz_visits/scheduling/application/visits_facade_service.dart';
import 'package:pluz_visits/scheduling/domain/repositories/visit_repository.dart';
import 'package:pluz_visits/scheduling/infrastructure/data_sources/visit_remote_data_provider.dart';
import 'package:pluz_visits/scheduling/infrastructure/repositories/visit_repository_impl.dart';
import 'package:pluz_visits/scheduling/presentation/views/visit_detail/bloc/visit_detail_bloc.dart';
import 'package:pluz_visits/scheduling/presentation/views/week/bloc/week_bloc.dart';
import 'package:pluz_visits/shared/infrastructure/http/api_client.dart';
import 'package:pluz_visits/shared/infrastructure/services/auth_status_notifier.dart';
import 'package:pluz_visits/shared/infrastructure/storage/token_storage.dart';
import 'package:pluz_visits/workforce/application/workforce_facade_service.dart';
import 'package:pluz_visits/workforce/domain/repositories/technician_repository.dart';
import 'package:pluz_visits/workforce/infrastructure/data_sources/technician_remote_data_provider.dart';
import 'package:pluz_visits/workforce/infrastructure/repositories/technician_repository_impl.dart';

/// Service locator for dependency injection.
final serviceLocator = GetIt.instance;

/// Registers every bounded context. [tokenStorage] and [httpClient] can be replaced in tests.
Future<void> setupDependencies({TokenStorage? tokenStorage, http.Client? httpClient}) async {
  await serviceLocator.reset();
  _shared(tokenStorage ?? SecureTokenStorage(), httpClient);
  _iam(httpClient);
  _workforce();
  _routing();
  _scheduling();
  _communications();
  _analytics();
}

void _shared(TokenStorage tokenStorage, http.Client? httpClient) {
  serviceLocator.registerLazySingleton<TokenStorage>(() => tokenStorage);
  serviceLocator.registerLazySingleton<AuthStatusNotifier>(() => AuthStatusNotifier(tokenStorage: serviceLocator()));
  serviceLocator.registerLazySingleton<AuthHttpClient>(
      () => AuthHttpClient(tokenStorage: serviceLocator(), authStatusNotifier: serviceLocator(), inner: httpClient));
  serviceLocator.registerLazySingleton<ApiClient>(() => ApiClient(client: serviceLocator<AuthHttpClient>()));
}

void _iam(http.Client? httpClient) {
  serviceLocator.registerLazySingleton<AuthRemoteDataProvider>(() => AuthRemoteDataProvider(client: httpClient));
  serviceLocator.registerLazySingleton<AuthRepository>(() => AuthRepositoryImpl(authRemoteDataProvider: serviceLocator()));
  serviceLocator.registerLazySingleton<IamFacadeService>(() => IamFacadeService(
        authRepository: serviceLocator(),
        tokenStorage: serviceLocator(),
        authStatusNotifier: serviceLocator(),
      ));
  serviceLocator.registerFactory<SignInBloc>(() => SignInBloc(iamFacadeService: serviceLocator()));
}

void _workforce() {
  serviceLocator.registerLazySingleton<TechnicianRemoteDataProvider>(() => TechnicianRemoteDataProvider(api: serviceLocator()));
  serviceLocator.registerLazySingleton<TechnicianRepository>(() => TechnicianRepositoryImpl(remote: serviceLocator()));
  serviceLocator.registerLazySingleton<WorkforceFacadeService>(() => WorkforceFacadeService(technicianRepository: serviceLocator()));
}

void _routing() {
  serviceLocator.registerLazySingleton<RouteRemoteDataProvider>(() => RouteRemoteDataProvider(api: serviceLocator()));
  serviceLocator.registerLazySingleton<RouteRepository>(() => RouteRepositoryImpl(remote: serviceLocator()));
  serviceLocator.registerLazySingleton<RoutingFacadeService>(() => RoutingFacadeService(routeRepository: serviceLocator()));
  serviceLocator.registerFactory<TodayBloc>(
      () => TodayBloc(routingFacadeService: serviceLocator(), workforceFacadeService: serviceLocator()));
}

void _scheduling() {
  serviceLocator.registerLazySingleton<VisitRemoteDataProvider>(() => VisitRemoteDataProvider(api: serviceLocator()));
  serviceLocator.registerLazySingleton<VisitRepository>(() => VisitRepositoryImpl(remote: serviceLocator()));
  serviceLocator.registerLazySingleton<VisitsFacadeService>(() => VisitsFacadeService(visitRepository: serviceLocator()));
  serviceLocator.registerFactory<VisitDetailBloc>(() => VisitDetailBloc(visitsFacadeService: serviceLocator()));
  serviceLocator.registerFactory<WeekBloc>(() => WeekBloc(visitsFacadeService: serviceLocator()));
}

void _communications() {
  serviceLocator.registerLazySingleton<ConversationRemoteDataProvider>(() => ConversationRemoteDataProvider(api: serviceLocator()));
  serviceLocator.registerLazySingleton<ConversationRepository>(() => ConversationRepositoryImpl(remote: serviceLocator()));
  serviceLocator.registerLazySingleton<ChatFacadeService>(() => ChatFacadeService(conversationRepository: serviceLocator()));
  serviceLocator.registerFactory<ChatBloc>(() => ChatBloc(chatFacadeService: serviceLocator()));
}

void _analytics() {
  serviceLocator.registerLazySingleton<IndicatorsRemoteDataProvider>(() => IndicatorsRemoteDataProvider(api: serviceLocator()));
  serviceLocator.registerLazySingleton<IndicatorsRepository>(() => IndicatorsRepositoryImpl(remote: serviceLocator()));
  serviceLocator.registerLazySingleton<IndicatorsFacadeService>(() => IndicatorsFacadeService(indicatorsRepository: serviceLocator()));
  serviceLocator.registerFactory<IndicatorsBloc>(() => IndicatorsBloc(indicatorsFacadeService: serviceLocator()));
}
