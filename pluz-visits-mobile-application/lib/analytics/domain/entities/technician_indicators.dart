enum IndicatorsPeriod { day, week }

class DayBar {
  const DayBar({required this.date, required this.label, required this.today, required this.attended, required this.absent, required this.others});

  final DateTime date;
  final String label;
  final bool today;
  final int attended;
  final int absent;
  final int others;

  int get total => attended + absent + others;
}

/// Progress of the technician against the 80 % customer presence goal.
class TechnicianIndicators {
  const TechnicianIndicators({
    required this.attended,
    required this.pending,
    required this.rescheduled,
    required this.absent,
    this.presence,
    required this.goal,
    required this.gapToGoal,
    required this.goalReached,
    required this.week,
  });

  final int attended;
  final int pending;
  final int rescheduled;
  final int absent;
  final int? presence;
  final int goal;
  final int gapToGoal;
  final bool goalReached;
  final List<DayBar> week;

  String get goalMessage {
    if (presence == null) return 'Cierra tu primera visita';
    if (goalReached) return 'Meta cumplida';
    return 'Te faltan $gapToGoal pts';
  }
}
