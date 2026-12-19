package com.skhu.skhucapstone.common.websocket;

import com.skhu.skhucapstone.chat.repository.ChatRoomRepository;
import com.skhu.skhucapstone.common.jwt.JwtUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StompAuthChannelInterceptorTest {

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private ChatRoomRepository chatRoomRepository;

    @InjectMocks
    private StompAuthChannelInterceptor interceptor;

    private Message<byte[]> subscribe(String destination, String userId) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination(destination);
        if (userId != null) {
            accessor.setUser(() -> userId);
        }
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    @Test
    @DisplayName("채팅방 참여자는 그 방을 구독할 수 있다")
    void participantCanSubscribe() {
        when(chatRoomRepository.existsByIdAndParticipant(10L, 1L)).thenReturn(true);
        Message<byte[]> message = subscribe("/topic/chat/10", "1");

        assertThat(interceptor.preSend(message, null)).isSameAs(message);
    }

    @Test
    @DisplayName("참여자가 아니면 남의 채팅방을 구독할 수 없다")
    void outsiderCannotSubscribe() {
        when(chatRoomRepository.existsByIdAndParticipant(10L, 3L)).thenReturn(false);

        assertThatThrownBy(() -> interceptor.preSend(subscribe("/topic/chat/10", "3"), null))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    @DisplayName("로그인하지 않은 연결은 구독할 수 없다")
    void anonymousCannotSubscribe() {
        assertThatThrownBy(() -> interceptor.preSend(subscribe("/topic/chat/10", null), null))
                .isInstanceOf(MessageDeliveryException.class);
        verify(chatRoomRepository, never()).existsByIdAndParticipant(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/topic/chat/*", "/topic/**", "/topic/chat/10/extra", "/topic/chat/abc", "/topic/other", "/topic/chat/"})
    @DisplayName("와일드카드나 정해진 형태가 아닌 주소는 구독할 수 없다")
    void wildcardCannotSubscribe(String destination) {
        assertThatThrownBy(() -> interceptor.preSend(subscribe(destination, "1"), null))
                .isInstanceOf(MessageDeliveryException.class);
        verify(chatRoomRepository, never()).existsByIdAndParticipant(any(), any());
    }

    @Test
    @DisplayName("유효한 토큰으로 연결하면 사용자 정보가 저장된다")
    void connectWithValidTokenSetsUser() {
        when(jwtUtil.isTokenValid("good")).thenReturn(true);
        when(jwtUtil.getUserId("good")).thenReturn(7L);

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer good");
        accessor.setLeaveMutable(true);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        interceptor.preSend(message, null);

        StompHeaderAccessor result = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        assertThat(result.getUser().getName()).isEqualTo("7");
    }
}
