package dev.battlearena.websocket;

import dev.battlearena.model.Player;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

/** Registers one player per connection; the session owns the player's lifetime. */
@Component
public class PlayerWebSocketHandler extends TextWebSocketHandler {
    public static final String PLAYER_ATTRIBUTE = PlayerWebSocketHandler.class.getName() + ".player";
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        session.getAttributes().remove(PLAYER_ATTRIBUTE);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws IOException {
        JsonNode root;
        try {
            root = mapper.readTree(message.getPayload());
        } catch (RuntimeException ex) {
            sendError(session, "INVALID_MESSAGE", "Message must be valid JSON");
            return;
        }
        if (root == null || !root.isObject() || !root.path("type").isString()) {
            sendError(session, "INVALID_MESSAGE", "Message must contain a type");
            return;
        }
        if (!"REGISTER".equals(root.path("type").asString())) {
            sendError(session, "UNKNOWN_TYPE", "Unsupported message type");
            return;
        }
        if (session.getAttributes().containsKey(PLAYER_ATTRIBUTE)) {
            sendError(session, "ALREADY_REGISTERED", "This connection is already registered");
            return;
        }
        JsonNode name = root.path("payload").path("displayName");
        if (!name.isString() || name.asString().isBlank() || name.asString().length() > 40) {
            sendError(session, "INVALID_DISPLAY_NAME", "Display name must be 1 to 40 characters");
            return;
        }
        Player player = new Player(UUID.randomUUID().toString(), name.asString().trim(), false, true);
        session.getAttributes().put(PLAYER_ATTRIBUTE, player);
        send(session, "REGISTERED", Map.of("playerId", player.id()));
    }

    private void sendError(WebSocketSession session, String code, String message) throws IOException {
        send(session, "ERROR", Map.of("code", code, "message", message));
    }

    private void send(WebSocketSession session, String type, Object payload) throws IOException {
        session.sendMessage(new TextMessage(mapper.writeValueAsString(Map.of("type", type, "payload", payload))));
    }
}
