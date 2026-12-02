import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:pluz_visits/communications/domain/entities/conversation.dart';
import 'package:pluz_visits/communications/presentation/views/chat/bloc/chat_bloc.dart';
import 'package:pluz_visits/shared/presentation/utils/enums/bloc_status.dart';
import 'package:pluz_visits/shared/presentation/utils/formatters.dart';
import 'package:pluz_visits/shared/presentation/utils/ui/theme.dart';
import 'package:pluz_visits/shared/presentation/widgets/error_banner.dart';

class ChatScreen extends StatefulWidget {
  const ChatScreen({super.key});

  @override
  State<ChatScreen> createState() => _ChatScreenState();
}

class _ChatScreenState extends State<ChatScreen> {
  final _draft = TextEditingController();

  @override
  void dispose() {
    _draft.dispose();
    super.dispose();
  }

  void _send(String text) {
    if (text.trim().isEmpty) return;
    context.read<ChatBloc>().add(ChatMessageSent(text));
    _draft.clear();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        backgroundColor: PluzColors.navy,
        foregroundColor: Colors.white,
        title: const Text('Chat con el cliente', style: TextStyle(fontWeight: FontWeight.w700)),
      ),
      body: BlocBuilder<ChatBloc, ChatState>(builder: (context, state) {
        if (state.status == Status.loading && state.conversation == null) return const Center(child: CircularProgressIndicator());
        final conversation = state.conversation;
        return Column(children: [
          Expanded(
            child: ListView(padding: const EdgeInsets.all(16), children: [
              Container(
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(color: PluzColors.blueSoft, borderRadius: BorderRadius.circular(12)),
                child: const Row(children: [
                  Icon(Icons.lock_outline, color: PluzColors.blue, size: 18),
                  SizedBox(width: 8),
                  Expanded(
                    child: Text('El cliente ve tus mensajes por el WhatsApp oficial de Pluz. No ve tu número.',
                        style: TextStyle(color: PluzColors.blue, fontWeight: FontWeight.w600, fontSize: 13)),
                  ),
                ]),
              ),
              const SizedBox(height: 12),
              if (state.errorMessage != null) ...[ErrorBanner(message: state.errorMessage!), const SizedBox(height: 12)],
              if (conversation != null && conversation.open)
                GridView.count(
                  crossAxisCount: 2,
                  shrinkWrap: true,
                  physics: const NeverScrollableScrollPhysics(),
                  mainAxisSpacing: 8,
                  crossAxisSpacing: 8,
                  childAspectRatio: 2.9,
                  children: [
                    for (final q in conversation.quickReplies)
                      OutlinedButton(
                        style: OutlinedButton.styleFrom(minimumSize: const Size(0, 48), padding: const EdgeInsets.symmetric(horizontal: 8)),
                        onPressed: state.sending ? null : () => _send(q),
                        child: Text(q, textAlign: TextAlign.center, style: const TextStyle(fontSize: 13.5)),
                      ),
                  ],
                )
              else
                Container(
                  padding: const EdgeInsets.all(12),
                  alignment: Alignment.center,
                  decoration: BoxDecoration(color: Colors.white, borderRadius: BorderRadius.circular(12)),
                  child: const Text('Chat cerrado', style: TextStyle(color: PluzColors.ink2, fontWeight: FontWeight.w600)),
                ),
              const SizedBox(height: 16),
              for (final m in conversation?.messages ?? const <ChatMessage>[]) _Bubble(message: m),
            ]),
          ),
          if (conversation?.open ?? false)
            SafeArea(
              top: false,
              child: Container(
                padding: const EdgeInsets.fromLTRB(12, 8, 12, 8),
                color: Colors.white,
                child: Row(children: [
                  Expanded(
                    child: TextField(
                      controller: _draft,
                      textInputAction: TextInputAction.send,
                      onSubmitted: _send,
                      decoration: const InputDecoration(hintText: 'Escribe un mensaje'),
                    ),
                  ),
                  const SizedBox(width: 8),
                  IconButton.filled(
                    tooltip: 'Enviar',
                    onPressed: state.sending ? null : () => _send(_draft.text),
                    icon: const Icon(Icons.send),
                  ),
                ]),
              ),
            ),
        ]);
      }),
    );
  }
}

class _Bubble extends StatelessWidget {
  const _Bubble({required this.message});

  final ChatMessage message;

  @override
  Widget build(BuildContext context) {
    final mine = message.sender == MessageSender.technician;
    final assistant = message.sender == MessageSender.assistant;
    final who = mine ? 'Tú' : (assistant ? 'Asistente de Pluz' : 'Cliente');
    return Align(
      alignment: mine ? Alignment.centerRight : Alignment.centerLeft,
      child: Container(
        constraints: const BoxConstraints(maxWidth: 300),
        margin: const EdgeInsets.only(bottom: 8),
        padding: const EdgeInsets.fromLTRB(12, 8, 12, 8),
        decoration: BoxDecoration(
          color: mine ? PluzColors.blueSoft : (assistant ? PluzColors.amberSoft : Colors.white),
          borderRadius: BorderRadius.only(
            topLeft: Radius.circular(mine ? 14 : 2),
            topRight: Radius.circular(mine ? 2 : 14),
            bottomLeft: const Radius.circular(14),
            bottomRight: const Radius.circular(14),
          ),
        ),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(who, style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: PluzColors.ink3)),
          const SizedBox(height: 2),
          Text(message.body),
          Align(
            alignment: Alignment.bottomRight,
            child: Text(instantTime(message.sentAt), style: const TextStyle(fontSize: 11, color: PluzColors.ink3)),
          ),
        ]),
      ),
    );
  }
}
