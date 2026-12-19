package com.skhu.skhucapstone.common.websocket;

import com.skhu.skhucapstone.chat.repository.ChatRoomRepository;
import com.skhu.skhucapstone.common.jwt.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    // 구독을 허용하는 주소는 채팅방 하나를 정확히 가리키는 이 형태뿐이다.
    // 브로커는 "/topic/chat/*"나 "/topic/**" 같은 와일드카드 구독도 받아주기 때문에,
    // 형태를 정확히 검사하지 않으면 한 번의 구독으로 모든 채팅방을 엿들을 수 있다.
    private static final Pattern CHAT_ROOM_TOPIC = Pattern.compile("^/topic/chat/(\\d{1,18})$");

    private final JwtUtil jwtUtil;
    private final ChatRoomRepository chatRoomRepository;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);

        if (accessor == null) {
            return message;
        }

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            authenticate(accessor);
        } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            validateSubscription(accessor);
        }

        return message;
    }

    private void authenticate(StompHeaderAccessor accessor) {
        String authHeader = accessor.getFirstNativeHeader("Authorization");

        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);
            if (jwtUtil.isTokenValid(token)) {
                Long userId = jwtUtil.getUserId(token);
                // Principal에 userId를 저장해 컨트롤러에서 꺼내 쓸 수 있도록 함
                accessor.setUser(() -> String.valueOf(userId));
            }
        }
    }

    // 구독은 "이 방에 오는 메시지를 나에게도 보내달라"는 요청이다.
    // 메시지를 보낼 때는 ChatService가 참여자인지 확인하지만 구독에는 검사가 없어서,
    // 채팅방 번호만 알면 남의 대화를 받아볼 수 있었다. 여기서 참여자만 통과시킨다.
    private void validateSubscription(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        Principal user = accessor.getUser();

        if (user == null) {
            throw denied("로그인이 필요합니다.", destination, null);
        }

        Matcher matcher = destination == null ? null : CHAT_ROOM_TOPIC.matcher(destination);
        if (matcher == null || !matcher.matches()) {
            throw denied("구독할 수 없는 주소입니다.", destination, user.getName());
        }

        Long chatRoomId = Long.parseLong(matcher.group(1));
        Long userId = Long.parseLong(user.getName());

        if (!chatRoomRepository.existsByIdAndParticipant(chatRoomId, userId)) {
            throw denied("해당 채팅방에 접근할 수 없습니다.", destination, user.getName());
        }
    }

    private MessageDeliveryException denied(String reason, String destination, String userId) {
        log.warn("채팅 구독을 거부했다. 이유={}, 주소={}, 사용자={}", reason, destination, userId);
        return new MessageDeliveryException(reason);
    }
}
