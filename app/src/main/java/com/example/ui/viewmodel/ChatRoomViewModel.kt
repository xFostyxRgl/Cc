package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.extractFriendlyFirestoreMessage
import com.example.data.model.Chat
import com.example.data.model.ChatMessage
import com.example.data.model.MessageType
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.data.repository.ChatRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ChatRoomViewModel(
    private val chatId: String,
    private val currentUserId: String,
    private val chatRepository: ChatRepository
) : ViewModel() {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private var typingClearJob: Job? = null

    val messagesState: StateFlow<UiState<List<ChatMessage>>> =
        chatRepository.observeChatMessages(chatId, currentUserId)
            .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error(extractFriendlyFirestoreMessage(firestoreError ?: error, "Failed to load messages")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    fun onTypingChanged(text: String) {
        typingClearJob?.cancel()
        if (text.isNotBlank()) {
            viewModelScope.launch { chatRepository.setTyping(chatId, true) }
            typingClearJob = viewModelScope.launch {
                delay(2500L)
                chatRepository.setTyping(chatId, false)
            }
        } else {
            viewModelScope.launch { chatRepository.setTyping(chatId, false) }
        }
    }

    fun markVisibleRead(messages: List<ChatMessage>) {
        viewModelScope.launch {
            chatRepository.markMessagesRead(chatId, messages)
        }
    }

    fun sendText(chat: Chat, sender: PublicProfile, text: String, onSent: () -> Unit = {}) {
        viewModelScope.launch {
            chatRepository.sendMessage(chat, sender, MessageType.TEXT, text = text)
                .onSuccess { onSent() }
                .onFailure { _events.tryEmit(extractFriendlyFirestoreMessage(it, "Failed to send message")) }
        }
    }

    fun sendMedia(chat: Chat, sender: PublicProfile, type: MessageType, mediaData: String, durationSec: Long = 0L) {
        viewModelScope.launch {
            chatRepository.sendMessage(
                chat = chat,
                sender = sender,
                messageType = type,
                mediaData = if (type != MessageType.VOICE) mediaData else null,
                audioData = if (type == MessageType.VOICE) mediaData else null,
                audioDurationSec = durationSec
            ).onFailure {
                _events.tryEmit(extractFriendlyFirestoreMessage(it, "Failed to send media"))
            }
        }
    }

    fun toggleReaction(message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            chatRepository.toggleReaction(chatId, message, emoji)
                .onFailure { _events.tryEmit(extractFriendlyFirestoreMessage(it, "Failed to react")) }
        }
    }

    fun deleteMessage(messageId: String) {
        viewModelScope.launch {
            chatRepository.deleteMessage(chatId, messageId)
                .onFailure { _events.tryEmit(extractFriendlyFirestoreMessage(it, "Failed to delete message")) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        typingClearJob?.cancel()
    }
}
