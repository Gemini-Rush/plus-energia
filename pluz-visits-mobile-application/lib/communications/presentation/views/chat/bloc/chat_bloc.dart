import 'dart:async';

import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:pluz_visits/communications/application/chat_facade_service.dart';
import 'package:pluz_visits/communications/domain/entities/conversation.dart';
import 'package:pluz_visits/shared/infrastructure/errors/api_exception.dart';
import 'package:pluz_visits/shared/presentation/utils/enums/bloc_status.dart';

abstract class ChatEvent {
  const ChatEvent();
}

class ChatStarted extends ChatEvent {
  const ChatStarted(this.visitId);

  final int visitId;
}

class ChatRefreshed extends ChatEvent {
  const ChatRefreshed();
}

class ChatMessageSent extends ChatEvent {
  const ChatMessageSent(this.text);

  final String text;
}

class ChatState {
  const ChatState({this.status = Status.initial, this.conversation, this.sending = false, this.errorMessage});

  final Status status;
  final Conversation? conversation;
  final bool sending;
  final String? errorMessage;

  bool get open => conversation?.open ?? false;

  ChatState copyWith({Status? status, Conversation? conversation, bool? sending, String? errorMessage}) => ChatState(
        status: status ?? this.status,
        conversation: conversation ?? this.conversation,
        sending: sending ?? this.sending,
        errorMessage: errorMessage,
      );
}

/// Chat with the customer during the arrival. Polls for customer replies.
class ChatBloc extends Bloc<ChatEvent, ChatState> {
  ChatBloc({required this.chatFacadeService, this.refreshInterval = const Duration(seconds: 6)}) : super(const ChatState()) {
    on<ChatStarted>(_onStarted);
    on<ChatRefreshed>(_onRefreshed);
    on<ChatMessageSent>(_onSent);
  }

  final ChatFacadeService chatFacadeService;
  final Duration? refreshInterval;
  int? _visitId;
  Timer? _timer;

  Future<void> _onStarted(ChatStarted event, Emitter<ChatState> emit) async {
    _visitId = event.visitId;
    emit(state.copyWith(status: Status.loading));
    try {
      emit(state.copyWith(status: Status.success, conversation: await chatFacadeService.conversation(event.visitId)));
      if (refreshInterval != null) _timer = Timer.periodic(refreshInterval!, (_) => add(const ChatRefreshed()));
    } catch (e) {
      emit(state.copyWith(status: Status.failure, errorMessage: errorMessage(e)));
    }
  }

  Future<void> _onRefreshed(ChatRefreshed event, Emitter<ChatState> emit) async {
    if (_visitId == null) return;
    try {
      emit(state.copyWith(conversation: await chatFacadeService.conversation(_visitId!)));
    } catch (_) {
      // keep the last messages
    }
  }

  Future<void> _onSent(ChatMessageSent event, Emitter<ChatState> emit) async {
    final current = state.conversation;
    if (_visitId == null || current == null || event.text.trim().isEmpty || !current.open) return;
    emit(state.copyWith(sending: true));
    try {
      final created = await chatFacadeService.send(_visitId!, event.text);
      emit(state.copyWith(
        sending: false,
        conversation: Conversation(open: current.open, quickReplies: current.quickReplies, messages: [...current.messages, ...created]),
      ));
    } catch (e) {
      emit(state.copyWith(sending: false, errorMessage: errorMessage(e)));
    }
  }

  @override
  Future<void> close() {
    _timer?.cancel();
    return super.close();
  }
}
