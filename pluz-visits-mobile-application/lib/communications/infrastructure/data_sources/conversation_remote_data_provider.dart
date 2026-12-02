import 'package:pluz_visits/communications/infrastructure/models/conversation_model.dart';
import 'package:pluz_visits/communications/infrastructure/repositories/constants/communications_api_constants.dart';
import 'package:pluz_visits/shared/infrastructure/http/api_client.dart';

class ConversationRemoteDataProvider {
  ConversationRemoteDataProvider({required this.api});

  final ApiClient api;

  Future<ConversationModel> getConversation(int visitId) async =>
      ConversationModel(await api.get(CommunicationsApiConstants.messages(visitId)) as Map<String, dynamic>);

  Future<List<ChatMessageModel>> send(int visitId, String text) async =>
      ((await api.post(CommunicationsApiConstants.messages(visitId), body: {'text': text})) as List)
          .map((m) => ChatMessageModel(m as Map<String, dynamic>))
          .toList();
}
