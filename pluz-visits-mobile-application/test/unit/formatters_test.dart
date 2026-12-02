import 'package:flutter_test/flutter_test.dart';
import 'package:pluz_visits/shared/presentation/utils/formatters.dart';

void main() {
  test('times and dates are written like in Peru', () {
    expect(time12('09:00:00'), '9:00 a. m.');
    expect(time12('12:00:00'), '12:00 p. m.');
    expect(windowLabel('14:00:00', '16:00:00'), '2:00 p. m. a 4:00 p. m.');
    expect(shortDate(DateTime(2026, 11, 25)), 'Mié 25 nov');
    expect(mondayOf(DateTime(2026, 11, 27)), DateTime(2026, 11, 23));
    expect(initialsOf('Carlos Ramos'), 'CR');
  });
}
