import 'package:pluz_visits/communications/domain/entities/conversation.dart';
import 'package:pluz_visits/communications/domain/repositories/conversation_repository.dart';

class ChatFacadeService {
  const ChatFacadeService({required this.conversationRepository});

  final ConversationRepository conversationRepository;

  Future<Conversation> conversation(int visitId) => conversationRepository.getConversation(visitId);

  Future<List<ChatMessage>> send(int visitId, String text) => conversationRepository.send(visitId, text.trim());
}
