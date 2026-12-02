package dev.battlearena.websocket;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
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

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PlayerWebSocketIntegrationTests {
    @LocalServerPort
    private int port;
    private final JsonMapper mapper = JsonMapper.builder().build();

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
