const _days = ['lun', 'mar', 'mié', 'jue', 'vie', 'sáb', 'dom'];
const _daysLong = ['lunes', 'martes', 'miércoles', 'jueves', 'viernes', 'sábado', 'domingo'];
const _months = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'set', 'oct', 'nov', 'dic'];

/// "09:00:00" -> "9:00 a. m." (Peruvian style).
String time12(String? value) {
  if (value == null || value.isEmpty) return '';
  final parts = value.split(':');
  final h = int.parse(parts[0]);
  final m = int.parse(parts[1]);
  final hour = h % 12 == 0 ? 12 : h % 12;
  return '$hour:${m.toString().padLeft(2, '0')} ${h < 12 ? 'a. m.' : 'p. m.'}';
}

String windowLabel(String? start, String? end) =>
    (start == null || end == null) ? '' : '${time12(start)} a ${time12(end)}';

/// DateTime -> "Mié 25 nov"
String shortDate(DateTime d) {
  final day = _days[d.weekday - 1];
  return '${day[0].toUpperCase()}${day.substring(1)} ${d.day} ${_months[d.month - 1]}';
}

/// DateTime -> "miércoles 25"
String longDay(DateTime d) => '${_daysLong[d.weekday - 1]} ${d.day}';

String isoDate(DateTime d) =>
    '${d.year}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';

DateTime parseIsoDate(String iso) {
  final p = iso.split('-').map(int.parse).toList();
  return DateTime(p[0], p[1], p[2]);
}

DateTime mondayOf(DateTime d) => DateTime(d.year, d.month, d.day).subtract(Duration(days: d.weekday - 1));

String weekdayShort(DateTime d) {
  final day = _days[d.weekday - 1];
  return '${day[0].toUpperCase()}${day.substring(1)}';
}

/// ISO instant -> "9:42 a. m." in local time.
String instantTime(String? iso) {
  if (iso == null) return '';
  final d = DateTime.parse(iso).toLocal();
  return time12('${d.hour}:${d.minute}');
}

String initialsOf(String name) =>
    name.split(RegExp(r'\s+')).where((w) => w.isNotEmpty).take(2).map((w) => w[0].toUpperCase()).join();

String firstName(String name) => name.split(RegExp(r'\s+')).first;
