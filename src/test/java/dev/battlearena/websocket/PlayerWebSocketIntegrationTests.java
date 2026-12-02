package dev.battlearena.websocket;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import dev.battlearena.exception.RoomException;
import dev.battlearena.service.RoomService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.awaitility.Awaitility.await;
import java.time.Duration;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PlayerWebSocketIntegrationTests {
    @LocalServerPort
    private int port;
    @Autowired
    private RoomService roomService;
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void hostStartsGameForAllReadyPlayers() throws Exception {
        var a = new LinkedBlockingQueue<String>();
        var b = new LinkedBlockingQueue<String>();
        WebSocket host = connect(a);
        WebSocket guest = connect(b);
        try {
            host.sendText("{\"type\":\"REGISTER\",\"payload\":{\"displayName\":\"Host\"}}", true).join();
            next(a);
            guest.sendText("{\"type\":\"REGISTER\",\"payload\":{\"displayName\":\"Guest\"}}", true).join();
            next(b);
            host.sendText("{\"type\":\"CREATE_ROOM\",\"payload\":{\"maxPlayers\":2}}", true).join();
            String roomId = next(a).path("payload").path("id").asString();
            guest.sendText("{\"type\":\"JOIN_ROOM\",\"payload\":{\"roomId\":\"" + roomId + "\"}}", true).join();
            next(a); next(b);
            assertError(guest, b, "{\"type\":\"START_GAME\"}", "NOT_ROOM_HOST");
            assertError(host, a, "{\"type\":\"START_GAME\"}", "PLAYERS_NOT_READY");
            host.sendText("{\"type\":\"SET_READY\",\"payload\":{\"ready\":true}}", true).join();
            next(a); next(b);
            guest.sendText("{\"type\":\"SET_READY\",\"payload\":{\"ready\":true}}", true).join();
            next(a); next(b);
            host.sendText("{\"type\":\"START_GAME\"}", true).join();
            JsonNode first = next(a);
            JsonNode second = next(b);
            assertEquals("GAME_STARTED", first.path("type").asString());
            assertEquals(first, second);
            assertEquals("IN_GAME", first.path("payload").path("status").asString());
            assertEquals(2, first.path("payload").path("gameState").path("players").size());
            host.sendClose(WebSocket.NORMAL_CLOSURE, "done").get(5, TimeUnit.SECONDS);
            assertFalse(next(b).path("payload").path("players").get(0).path("connected").booleanValue());
        } finally {
            if (!host.isOutputClosed()) host.sendClose(WebSocket.NORMAL_CLOSURE, "done").join();
            guest.sendClose(WebSocket.NORMAL_CLOSURE, "done").join();
        }
    }

    @Test
    void roomMembersReceiveUpdatesAndDisconnectTransfersHost() throws Exception {
        var hostMessages = new LinkedBlockingQueue<String>();
        var guestMessages = new LinkedBlockingQueue<String>();
        WebSocket host = connect(hostMessages);
        WebSocket guest = connect(guestMessages);
        try {
            host.sendText("{\"type\":\"REGISTER\",\"payload\":{\"displayName\":\"Host\"}}", true).join();
            next(hostMessages);
            guest.sendText("{\"type\":\"REGISTER\",\"payload\":{\"displayName\":\"Guest\"}}", true).join();
            String guestId = next(guestMessages).path("payload").path("playerId").asString();
            host.sendText("{\"type\":\"CREATE_ROOM\",\"payload\":{\"maxPlayers\":2}}", true).join();
            String roomId = next(hostMessages).path("payload").path("id").asString();
            guest.sendText("{\"type\":\"JOIN_ROOM\",\"payload\":{\"roomId\":\"" + roomId + "\"}}", true).join();
            assertEquals(2, next(hostMessages).path("payload").path("players").size());
            assertEquals("ROOM_UPDATED", next(guestMessages).path("type").asString());
            guest.sendText("{\"type\":\"SET_READY\",\"payload\":{\"ready\":true}}", true).join();
            assertTrue(next(hostMessages).path("payload").path("players").get(1).path("ready").booleanValue());
            assertTrue(next(guestMessages).path("payload").path("players").get(1).path("ready").booleanValue());
            guest.sendText("{\"type\":\"LEAVE_ROOM\"}", true).join();
            assertEquals(1, next(hostMessages).path("payload").path("players").size());
            assertEquals("ROOM_LEFT", next(guestMessages).path("type").asString());
            assertError(guest, guestMessages, "{\"type\":\"SET_READY\",\"payload\":{\"ready\":true}}", "NOT_IN_ROOM");
            guest.sendText("{\"type\":\"JOIN_ROOM\",\"payload\":{\"roomId\":\"" + roomId + "\"}}", true).join();
            next(hostMessages);
            next(guestMessages);
            host.sendClose(WebSocket.NORMAL_CLOSURE, "done").get(5, TimeUnit.SECONDS);
            JsonNode updated = next(guestMessages).path("payload");
            assertEquals(guestId, updated.path("hostPlayerId").asString());
            assertEquals(1, updated.path("players").size());
        } finally {
            if (!host.isOutputClosed()) host.sendClose(WebSocket.NORMAL_CLOSURE, "done").join();
            guest.sendClose(WebSocket.NORMAL_CLOSURE, "done").join();
        }
    }

    private WebSocket connect(BlockingQueue<String> messages) throws Exception {
        return HttpClient.newHttpClient().newWebSocketBuilder()
                .buildAsync(URI.create("ws://localhost:" + port + "/ws"), new Listener(messages))
                .get(5, TimeUnit.SECONDS);
    }

    @Test
    void createsRoomAndCleansUpOnDisconnect() throws Exception {
        var messages = new LinkedBlockingQueue<String>();
        WebSocket socket = HttpClient.newHttpClient().newWebSocketBuilder()
                .buildAsync(URI.create("ws://localhost:" + port + "/ws"), new Listener(messages))
                .get(5, TimeUnit.SECONDS);
        String roomId;
        try {
            assertError(socket, messages, "{\"type\":\"CREATE_ROOM\",\"payload\":{\"maxPlayers\":2}}", "NOT_REGISTERED");
            socket.sendText("{\"type\":\"REGISTER\",\"payload\":{\"displayName\":\"Alice\"}}", true).join();
            String playerId = next(messages).path("payload").path("playerId").asString();
            assertError(socket, messages, "{\"type\":\"CREATE_ROOM\",\"payload\":{\"maxPlayers\":2.5}}", "INVALID_MESSAGE");
            assertError(socket, messages, "{\"type\":\"CREATE_ROOM\",\"payload\":{\"maxPlayers\":1}}", "INVALID_ARGUMENT");
            socket.sendText("{\"type\":\"CREATE_ROOM\",\"payload\":{\"maxPlayers\":4}}", true).join();
            JsonNode response = next(messages);
            assertEquals("ROOM_CREATED", response.path("type").asString());
            JsonNode room = response.path("payload");
            roomId = room.path("id").asString();
            assertEquals(playerId, room.path("hostPlayerId").asString());
            assertEquals(4, room.path("maxPlayers").intValue());
            assertEquals("WAITING", room.path("status").asString());
            assertEquals(playerId, room.path("players").get(0).path("id").asString());
            assertEquals(roomId, roomService.findRoom(roomId).id());
            assertError(socket, messages, "{\"type\":\"CREATE_ROOM\",\"payload\":{\"maxPlayers\":2}}", "PLAYER_ALREADY_IN_ROOM");
        } finally {
            socket.sendClose(WebSocket.NORMAL_CLOSURE, "done").get(5, TimeUnit.SECONDS);
        }
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertEquals(RoomException.Code.ROOM_NOT_FOUND,
                        assertThrows(RoomException.class, () -> roomService.findRoom(roomId)).getCode()));
    }

    @Test
    void registersAndRejectsInvalidMessagesOverWebSocket() throws Exception {
        var messages = new LinkedBlockingQueue<String>();
        WebSocket socket = HttpClient.newHttpClient().newWebSocketBuilder()
                .buildAsync(URI.create("ws://localhost:" + port + "/ws"), new Listener(messages))
                .get(5, TimeUnit.SECONDS);
        try {
            assertError(socket, messages, "not json", "INVALID_MESSAGE");
            assertError(socket, messages, "{\"type\":\"UNKNOWN\"}", "UNKNOWN_TYPE");
            assertError(socket, messages, "{\"type\":\"REGISTER\",\"payload\":{\"displayName\":\"  \"}}", "INVALID_DISPLAY_NAME");
            socket.sendText("{\"type\":\"REGISTER\",\"payload\":{\"displayName\":\"Alice\"}}", true).join();
            JsonNode response = next(messages);
            assertEquals("REGISTERED", response.path("type").asString());
            assertDoesNotThrow(() -> java.util.UUID.fromString(response.path("payload").path("playerId").asString()));
            assertError(socket, messages, "{\"type\":\"REGISTER\",\"payload\":{\"displayName\":\"Bob\"}}", "ALREADY_REGISTERED");
        } finally {
            socket.sendClose(WebSocket.NORMAL_CLOSURE, "done").get(5, TimeUnit.SECONDS);
        }
    }

    private void assertError(WebSocket socket, BlockingQueue<String> messages, String input, String code) throws Exception {
        socket.sendText(input, true).join();
        JsonNode response = next(messages);
        assertEquals("ERROR", response.path("type").asString());
        assertEquals(code, response.path("payload").path("code").asString());
    }

    private JsonNode next(BlockingQueue<String> messages) throws Exception {
        String message = messages.poll(5, TimeUnit.SECONDS);
        assertNotNull(message, "Server did not respond");
        return mapper.readTree(message);
    }

    private static final class Listener implements WebSocket.Listener {
        private final BlockingQueue<String> messages;
        private final StringBuilder current = new StringBuilder();

        private Listener(BlockingQueue<String> messages) {
            this.messages = messages;
        }

        @Override
        public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
            current.append(data);
            if (last) {
                messages.add(current.toString());
                current.setLength(0);
            }
            socket.request(1);
            return CompletableFuture.completedFuture(null);
        }
    }
}
