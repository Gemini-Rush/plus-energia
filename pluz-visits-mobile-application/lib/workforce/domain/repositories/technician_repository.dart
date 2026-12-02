import 'package:pluz_visits/workforce/domain/entities/technician.dart';

abstract class TechnicianRepository {
  Future<Technician> getMe();
}
