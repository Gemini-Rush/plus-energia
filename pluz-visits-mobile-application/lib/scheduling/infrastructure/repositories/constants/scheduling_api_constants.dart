class SchedulingApiConstants {
  static const String myVisits = 'technicians/me/visits';
  static String visit(int id) => 'technicians/me/visits/$id';
  static String codeConfirmations(int id) => 'technicians/me/visits/$id/code-confirmations';
  static String completion(int id) => 'technicians/me/visits/$id/completion';
  static String absence(int id) => 'technicians/me/visits/$id/absence';
}
