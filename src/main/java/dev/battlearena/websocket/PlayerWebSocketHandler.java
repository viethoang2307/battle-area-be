package dev.battlearena.websocket;

import dev.battlearena.model.Player;
import dev.battlearena.model.Room;
import dev.battlearena.exception.RoomException;
import dev.battlearena.service.RoomService;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Registers one player per connection; the session owns the player's lifetime. */
@Component
public class PlayerWebSocketHandler extends TextWebSocketHandler {
    public static final String PLAYER_ATTRIBUTE = PlayerWebSocketHandler.class.getName() + ".player";
    private static final String ROOM_ATTRIBUTE = PlayerWebSocketHandler.class.getName() + ".room";
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final RoomService roomService;
    private final Map<String, WebSocketSession> sessions = new HashMap<>();
    private final Object roomLock = new Object();

    public PlayerWebSocketHandler(RoomService roomService) {
        this.roomService = roomService;
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        synchronized (roomLock) {
            Player player = (Player) session.getAttributes().remove(PLAYER_ATTRIBUTE);
            String roomId = (String) session.getAttributes().remove(ROOM_ATTRIBUTE);
            if (player != null) {
                sessions.remove(player.id());
            }
            if (player != null && roomId != null) {
                Room updated = roomService.disconnectPlayer(roomId, player.id());
                if (updated != null) {
                    broadcast(updated);
                }
            }
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws IOException {
        synchronized (roomLock) {
            handleMessage(session, message);
        }
    }

    private void handleMessage(WebSocketSession session, TextMessage message) throws IOException {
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
        switch (root.path("type").asString()) {
            case "REGISTER" -> register(session, root);
            case "CREATE_ROOM" -> createRoom(session, root);
            case "JOIN_ROOM" -> joinRoom(session, root);
            case "SET_READY" -> setReady(session, root);
            case "LEAVE_ROOM" -> leaveRoom(session);
            case "START_GAME" -> startGame(session);
            default -> sendError(session, "UNKNOWN_TYPE", "Unsupported message type");
        }
    }

    private void startGame(WebSocketSession session) throws IOException {
        Player player = requirePlayer(session);
        if (player == null) return;
        String roomId = requireRoom(session);
        if (roomId == null) return;
        try {
            broadcast(roomService.startGame(roomId, player.id()), "GAME_STARTED");
        } catch (RoomException ex) {
            sendError(session, ex.getCode().name(), ex.getMessage());
        }
    }

    private void register(WebSocketSession session, JsonNode root) throws IOException {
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
        sessions.put(player.id(), session);
        send(session, "REGISTERED", Map.of("playerId", player.id()));
    }

    private void joinRoom(WebSocketSession session, JsonNode root) throws IOException {
        Player player = requirePlayer(session);
        if (player == null) return;
        JsonNode id = root.path("payload").path("roomId");
        if (!id.isString() || id.asString().isBlank()) {
            sendError(session, "INVALID_MESSAGE", "roomId must be a non-empty string");
            return;
        }
        try {
            Room room = roomService.joinRoom(id.asString(), player);
            session.getAttributes().put(ROOM_ATTRIBUTE, room.id());
            broadcast(room);
        } catch (RoomException ex) {
            sendError(session, ex.getCode().name(), ex.getMessage());
        }
    }

    private void setReady(WebSocketSession session, JsonNode root) throws IOException {
        Player player = requirePlayer(session);
        if (player == null) return;
        String roomId = requireRoom(session);
        if (roomId == null) return;
        JsonNode ready = root.path("payload").path("ready");
        if (!ready.isBoolean()) {
            sendError(session, "INVALID_MESSAGE", "ready must be a boolean");
            return;
        }
        try {
            broadcast(roomService.setReady(roomId, player.id(), ready.booleanValue()));
        } catch (RoomException ex) {
            sendError(session, ex.getCode().name(), ex.getMessage());
        }
    }

    private void leaveRoom(WebSocketSession session) throws IOException {
        Player player = requirePlayer(session);
        if (player == null) return;
        String roomId = requireRoom(session);
        if (roomId == null) return;
        try {
            Room room = roomService.leaveRoom(roomId, player.id());
            session.getAttributes().remove(ROOM_ATTRIBUTE);
            // Notify remaining members even if the departing client's send fails.
            if (room != null) broadcast(room);
            send(session, "ROOM_LEFT", Map.of("roomId", roomId));
        } catch (RoomException ex) {
            sendError(session, ex.getCode().name(), ex.getMessage());
        }
    }

    private Player requirePlayer(WebSocketSession session) throws IOException {
        Player player = (Player) session.getAttributes().get(PLAYER_ATTRIBUTE);
        if (player == null) sendError(session, "NOT_REGISTERED", "Register first");
        return player;
    }

    private String requireRoom(WebSocketSession session) throws IOException {
        String roomId = (String) session.getAttributes().get(ROOM_ATTRIBUTE);
        if (roomId == null) sendError(session, "NOT_IN_ROOM", "Join a room first");
        return roomId;
    }

    private void broadcast(Room room) {
        broadcast(room, "ROOM_UPDATED");
    }

    private void broadcast(Room room, String type) {
        var failed = new ArrayList<WebSocketSession>();
        for (Player player : room.players()) {
            WebSocketSession target = sessions.get(player.id());
            if (target == null) continue;
            if (!target.isOpen()) {
                failed.add(target);
                continue;
            }
            try {
                send(target, type, room);
            } catch (IOException | IllegalStateException ex) {
                failed.add(target);
            }
        }
        for (WebSocketSession target : failed) {
            afterConnectionClosed(target, CloseStatus.SERVER_ERROR);
            try {
                target.close(CloseStatus.SERVER_ERROR);
            } catch (IOException ignored) {
                // Cleanup has already run; the connection is unusable.
            }
        }
    }

    private void createRoom(WebSocketSession session, JsonNode root) throws IOException {
        Player player = (Player) session.getAttributes().get(PLAYER_ATTRIBUTE);
        if (player == null) {
            sendError(session, "NOT_REGISTERED", "Register before creating a room");
            return;
        }
        JsonNode capacity = root.path("payload").path("maxPlayers");
        if (!capacity.isInt()) {
            sendError(session, "INVALID_MESSAGE", "maxPlayers must be a 32-bit integer");
            return;
        }
        try {
            Room room = roomService.createRoom(player, capacity.intValue());
            session.getAttributes().put(ROOM_ATTRIBUTE, room.id());
            send(session, "ROOM_CREATED", room);
        } catch (RoomException ex) {
            sendError(session, ex.getCode().name(), ex.getMessage());
        }
    }

    private void sendError(WebSocketSession session, String code, String message) throws IOException {
        send(session, "ERROR", Map.of("code", code, "message", message));
    }

    private void send(WebSocketSession session, String type, Object payload) throws IOException {
        session.sendMessage(new TextMessage(mapper.writeValueAsString(Map.of("type", type, "payload", payload))));
    }
}
