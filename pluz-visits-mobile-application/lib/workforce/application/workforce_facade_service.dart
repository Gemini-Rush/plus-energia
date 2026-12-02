import 'package:pluz_visits/workforce/domain/entities/technician.dart';
import 'package:pluz_visits/workforce/domain/repositories/technician_repository.dart';

class WorkforceFacadeService {
  WorkforceFacadeService({required this.technicianRepository});

  final TechnicianRepository technicianRepository;
  Technician? _cached;

  /// Profile of the signed in technician (cached for the session).
  Future<Technician> me({bool refresh = false}) async {
    if (_cached != null && !refresh) return _cached!;
    return _cached = await technicianRepository.getMe();
  }

  void clear() => _cached = null;
}
