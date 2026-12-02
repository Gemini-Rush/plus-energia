/// Profile of the signed in technician.
class Technician {
  const Technician({
    required this.id,
    required this.fullName,
    required this.initials,
    required this.zoneLabel,
    required this.languages,
    required this.contractorName,
  });

  final int id;
  final String fullName;
  final String initials;
  final String zoneLabel;
  final List<String> languages;
  final String contractorName;

  String get firstName => fullName.split(' ').first;
}
