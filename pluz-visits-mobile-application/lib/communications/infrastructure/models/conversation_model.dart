import 'package:pluz_visits/communications/domain/entities/conversation.dart';

class ChatMessageModel {
  const ChatMessageModel(this.json);

  final Map<String, dynamic> json;

  ChatMessage toDomain() => ChatMessage(
        id: (json['id'] as num).toInt(),
        sender: switch (json['sender']) {
          'TECHNICIAN' => MessageSender.technician,
          'CUSTOMER' => MessageSender.customer,
          _ => MessageSender.assistant,
        },
        body: json['body'] as String,
        sentAt: json['sentAt'] as String,
      );
}

class ConversationModel {
  const ConversationModel(this.json);

  final Map<String, dynamic> json;

  Conversation toDomain() => Conversation(
        open: json['open'] as bool? ?? false,
        quickReplies: ((json['quickReplies'] as List?) ?? const []).cast<String>(),
        messages: ((json['messages'] as List?) ?? const [])
            .map((m) => ChatMessageModel(m as Map<String, dynamic>).toDomain())
            .toList(),
      );
}
