/// Photo sent by the customer and reviewed by the AI. Only accepted photos reach the technician.
class PhotoEvidence {
  const PhotoEvidence({required this.type, required this.typeLabel, required this.accepted, this.url, this.note});

  final String type;
  final String typeLabel;
  final bool accepted;
  final String? url;
  final String? note;
}

/// A feasibility visit assigned to the technician.
class Visit {
  const Visit({
    required this.id,
    required this.requestNumber,
    required this.status,
    required this.statusLabel,
    required this.customerName,
    required this.attendeeName,
    required this.maskedPhone,
    required this.languageLabel,
    required this.street,
    this.reference,
    this.district,
    required this.zoneLabel,
    required this.latitude,
    required this.longitude,
    this.visitDate,
    this.windowStart,
    this.windowEnd,
    this.routeOrder,
    this.estimatedArrival,
    this.onTheWayAt,
    required this.photos,
    required this.photosSummary,
    required this.chatOpen,
  });

  final int id;
  final String requestNumber;
  final String status;
  final String statusLabel;
  final String customerName;
  final String attendeeName;
  final String maskedPhone;
  final String languageLabel;
  final String street;
  final String? reference;
  final String? district;
  final String zoneLabel;
  final double latitude;
  final double longitude;
  final DateTime? visitDate;
  final String? windowStart;
  final String? windowEnd;
  final int? routeOrder;
  final String? estimatedArrival;
  final String? onTheWayAt;
  final List<PhotoEvidence> photos;
  final String photosSummary;
  final bool chatOpen;

  bool get isWaiting => status == 'CONFIRMADO' || status == 'REPROGRAMADO';
  bool get isAttending => status == 'ATENDIENDO';
  bool get isAttended => status == 'ATENDIDO';
  bool get isAbsent => status == 'AUSENTE';
  bool get isClosed => isAttended || isAbsent || status == 'CANCELADO';
  bool get canMarkAbsent => isWaiting || isAttending;

  /// The person who receives the technician differs from the account holder (e.g. a relative).
  bool get hasDifferentAttendee => attendeeName != customerName;

  PhotoEvidence? photo(String type) {
    for (final p in photos) {
      if (p.type == type && p.accepted) return p;
    }
    return null;
  }
}
