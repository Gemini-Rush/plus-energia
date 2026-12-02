/// JSON payloads shaped exactly like the backend resources.
Map<String, dynamic> stopJson(int id, int order, String name, String status,
        {bool current = false, bool onTheWay = false, String start = '09:00:00'}) =>
    {
      'order': order,
      'appointmentId': id,
      'customerName': name,
      'attendeeName': name,
      'street': 'Av. Los Pinos 214',
      'reference': 'Frente a la bodega verde',
      'district': 'Independencia',
      'latitude': -11.99,
      'longitude': -77.05,
      'language': 'ESPANOL',
      'languageLabel': 'Español',
      'windowStart': start,
      'windowEnd': '11:00:00',
      'estimatedArrival': '09:10:00',
      'status': status,
      'statusLabel': status == 'CONFIRMADO' ? 'Confirmado' : status,
      'onTheWay': onTheWay,
      'current': current,
      'photosSummary': 'Falta 1 foto',
    };

Map<String, dynamic> routeJson({bool started = false, List<Map<String, dynamic>>? stops, int? currentId}) {
  final s = stops ??
      [
        stopJson(1, 1, 'María Quispe', 'CONFIRMADO', current: true, onTheWay: started),
        stopJson(2, 2, 'Rosa Huamán', 'CONFIRMADO', start: '10:00:00'),
        stopJson(3, 3, 'Pedro Mamani', 'CONFIRMADO', start: '11:00:00'),
      ];
  return {
    'technicianId': 7,
    'technicianName': 'Carlos Ramos',
    'zone': 'PANAMERICANA',
    'zoneLabel': 'Panamericana',
    'languages': ['Español', 'Quechua'],
    'date': '2026-11-25',
    'started': started,
    'startedAt': started ? '2026-11-25T13:30:00Z' : null,
    'baseLatitude': -11.9968,
    'baseLongitude': -77.0612,
    'totalStops': s.length,
    'closedStops': s.where((x) => x['status'] == 'ATENDIDO' || x['status'] == 'AUSENTE').length,
    'currentAppointmentId': currentId ?? (s.isEmpty ? null : s.first['appointmentId']),
    'stops': s,
  };
}

Map<String, dynamic> visitJson({int id = 1, String status = 'CONFIRMADO', bool chatOpen = false}) => {
      'id': id,
      'requestNumber': 'FAC-261125-0001',
      'status': status,
      'statusLabel': {'CONFIRMADO': 'Confirmado', 'ATENDIENDO': 'Atendiendo', 'ATENDIDO': 'Atendido', 'AUSENTE': 'Cliente ausente'}[status] ?? status,
      'customer': {
        'fullName': 'María Quispe',
        'attendeeName': 'Elsa Quispe',
        'maskedPhone': '*** *** 321',
        'language': 'ESPANOL',
        'languageLabel': 'Español',
      },
      'address': {
        'street': 'Av. Los Pinos 214',
        'reference': 'Frente a la bodega verde',
        'district': 'Independencia',
        'zone': 'PANAMERICANA',
        'zoneLabel': 'Panamericana',
        'latitude': -11.99,
        'longitude': -77.05,
      },
      'visitDate': '2026-11-25',
      'windowStart': '09:00:00',
      'windowEnd': '11:00:00',
      'technicianId': 7,
      'technicianName': 'Carlos Ramos',
      'routeOrder': 1,
      'estimatedArrival': '09:10:00',
      'onTheWayAt': null,
      'rescheduleCount': 0,
      'offeredDates': null,
      'photos': [
        {'type': 'FACHADA', 'typeLabel': 'Fachada', 'reviewStatus': 'REVISADA_IA', 'reviewStatusLabel': 'Revisada por IA', 'url': null, 'note': null},
      ],
      'photosSummary': 'Falta 1 foto',
      'canReschedule': true,
      'chatOpen': chatOpen,
      'visitCode': null,
    };

Map<String, dynamic> technicianJson() => {
      'id': 7,
      'fullName': 'Carlos Ramos',
      'initials': 'CR',
      'zone': 'PANAMERICANA',
      'zoneLabel': 'Panamericana',
      'languages': [
        {'code': 'ESPANOL', 'label': 'Español'},
        {'code': 'QUECHUA', 'label': 'Quechua'},
      ],
      'contractorId': 1,
      'contractorName': 'Contratista Lima 1',
      'baseLatitude': -11.9968,
      'baseLongitude': -77.0612,
      'phone': '987000111',
    };
