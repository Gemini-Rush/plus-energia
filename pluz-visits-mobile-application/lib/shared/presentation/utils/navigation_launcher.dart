import 'package:url_launcher/url_launcher.dart';

/// Opens turn-by-turn navigation (Google Maps app or web) to a point.
Future<bool> openDirections(double latitude, double longitude) {
  final uri = Uri.parse('https://www.google.com/maps/dir/?api=1&destination=$latitude,$longitude&travelmode=driving');
  return launchUrl(uri, mode: LaunchMode.externalApplication);
}
