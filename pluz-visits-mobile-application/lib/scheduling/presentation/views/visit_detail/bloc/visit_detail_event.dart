abstract class VisitDetailEvent {
  const VisitDetailEvent();
}

class VisitDetailStarted extends VisitDetailEvent {
  const VisitDetailStarted(this.visitId);

  final int visitId;
}

class VisitCodeChanged extends VisitDetailEvent {
  const VisitCodeChanged(this.code);

  final String code;
}

class VisitCodeSubmitted extends VisitDetailEvent {
  const VisitCodeSubmitted();
}

class VisitCompleted extends VisitDetailEvent {
  const VisitCompleted();
}

class VisitMarkedAbsent extends VisitDetailEvent {
  const VisitMarkedAbsent();
}
