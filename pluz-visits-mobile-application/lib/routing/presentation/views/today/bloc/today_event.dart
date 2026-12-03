abstract class TodayEvent {
  const TodayEvent();
}

/// First load of the day (profile, route and route changes).
class TodayStarted extends TodayEvent {
  const TodayStarted();
}

/// Silent reload (pull to refresh, timer, or coming back from a visit).
class TodayRefreshed extends TodayEvent {
  const TodayRefreshed();
}

class RouteStartRequested extends TodayEvent {
  const RouteStartRequested();
}

class TodayNoticeDismissed extends TodayEvent {
  const TodayNoticeDismissed();
}

/// The technician dragged a pending stop from [oldIndex] to [newIndex] among the movable stops.
class RouteStopMoved extends TodayEvent {
  const RouteStopMoved({required this.oldIndex, required this.newIndex});

  final int oldIndex;
  final int newIndex;
}
