import 'package:pluz_visits/communications/domain/entities/conversation.dart';

abstract class ConversationRepository {
  Future<Conversation> getConversation(int visitId);
  Future<List<ChatMessage>> send(int visitId, String text);
}
