import 'package:flutter_test/flutter_test.dart';
import 'package:pluz_visits/analytics/infrastructure/models/technician_indicators_model.dart';
import 'package:pluz_visits/communications/domain/entities/conversation.dart';
import 'package:pluz_visits/communications/infrastructure/models/conversation_model.dart';
import 'package:pluz_visits/routing/infrastructure/models/technician_route_model.dart';
import 'package:pluz_visits/scheduling/infrastructure/models/visit_response_model.dart';
import 'package:pluz_visits/workforce/infrastructure/models/technician_response_model.dart';

import '../helpers/fixtures.dart';

void main() {
  test('route keeps the order of the API and finds the current stop', () {
    final route = TechnicianRouteModel(routeJson(started: true)).toDomain();
    expect(route.stops.map((s) => s.customerName), ['María Quispe', 'Rosa Huamán', 'Pedro Mamani']);
    expect(route.currentStop!.customerName, 'María Quispe');
    expect(route.currentStop!.displayStatus, 'En camino');
    expect(route.pendingStops, 3);
    expect(route.finished, isFalse);
  });

  test('visit maps customer, attendee and accepted photos', () {
    final visit = VisitResponseModel(visitJson()).toDomain();
    expect(visit.hasDifferentAttendee, isTrue);
    expect(visit.photo('FACHADA'), isNotNull);
    expect(visit.photo('MEDIDOR'), isNull);
    expect(visit.isWaiting, isTrue);
    expect(visit.canMarkAbsent, isTrue);
  });

  test('indicators explain the gap to the goal', () {
    final data = TechnicianIndicatorsModel({
      'counts': {'attended': 3, 'pending': 2, 'rescheduled': 0, 'absent': 1},
      'presence': {'value': 75, 'baseline': 10, 'goal': 80, 'gapToGoal': 5, 'goalReached': false},
      'week': [
        {'date': '2026-11-23', 'dayLabel': 'Lun', 'today': false, 'attended': 2, 'absent': 1, 'others': 0, 'total': 3},
      ],
    }).toDomain();
    expect(data.goalMessage, 'Te faltan 5 pts');
    expect(data.week.single.total, 3);
  });

  test('conversation and technician profile', () {
    final c = ConversationModel({
      'appointmentId': 1,
      'open': true,
      'quickReplies': ['Ya llegué'],
      'messages': [
        {'id': 1, 'appointmentId': 1, 'sender': 'ASSISTANT', 'body': 'Hola', 'sentAt': '2026-11-25T14:00:00Z'},
      ],
    }).toDomain();
    expect(c.messages.single.sender, MessageSender.assistant);
    final t = TechnicianResponseModel(technicianJson()).toDomain();
    expect(t.firstName, 'Carlos');
    expect(t.languages, ['Español', 'Quechua']);
  });
}
