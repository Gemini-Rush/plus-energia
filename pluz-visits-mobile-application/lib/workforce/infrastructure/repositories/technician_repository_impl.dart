import 'package:pluz_visits/workforce/domain/entities/technician.dart';
import 'package:pluz_visits/workforce/domain/repositories/technician_repository.dart';
import 'package:pluz_visits/workforce/infrastructure/data_sources/technician_remote_data_provider.dart';

class TechnicianRepositoryImpl implements TechnicianRepository {
  const TechnicianRepositoryImpl({required this.remote});

  final TechnicianRemoteDataProvider remote;

  @override
  Future<Technician> getMe() async => (await remote.getMe()).toDomain();
}
