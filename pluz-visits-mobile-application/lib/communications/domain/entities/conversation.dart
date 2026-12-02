enum MessageSender { technician, customer, assistant }

class ChatMessage {
  const ChatMessage({required this.id, required this.sender, required this.body, required this.sentAt});

  final int id;
  final MessageSender sender;
  final String body;
  final String sentAt;
}

/// Chat between technician and customer. The customer reads it in the official Pluz WhatsApp.
class Conversation {
  const Conversation({required this.open, required this.quickReplies, required this.messages});

  final bool open;
  final List<String> quickReplies;
  final List<ChatMessage> messages;
}
