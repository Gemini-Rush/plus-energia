import 'package:pluz_visits/communications/domain/entities/conversation.dart';
import 'package:pluz_visits/communications/domain/repositories/conversation_repository.dart';
import 'package:pluz_visits/communications/infrastructure/data_sources/conversation_remote_data_provider.dart';

class ConversationRepositoryImpl implements ConversationRepository {
  const ConversationRepositoryImpl({required this.remote});

  final ConversationRemoteDataProvider remote;

  @override
  Future<Conversation> getConversation(int visitId) async => (await remote.getConversation(visitId)).toDomain();

  @override
  Future<List<ChatMessage>> send(int visitId, String text) async =>
      (await remote.send(visitId, text)).map((m) => m.toDomain()).toList();
}
