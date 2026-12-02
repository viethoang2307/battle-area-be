package dev.battlearena.service;

import dev.battlearena.exception.RoomException;
import dev.battlearena.model.Player;
import dev.battlearena.model.RoomStatus;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static dev.battlearena.exception.RoomException.Code.*;
import static org.junit.jupiter.api.Assertions.*;

class RoomServiceTests {
    private final RoomService service = new RoomService();

    private static Player player(String id) {
        return new Player(id, id, false, true);
    }

    @Test
    void startsOnlyWhenHostAndAllPlayersAreReady() {
        var room = service.createRoom(player("host"), 2);
        assertCode(NOT_ENOUGH_PLAYERS, () -> service.startGame(room.id(), "host"));
        service.joinRoom(room.id(), player("guest"));
        assertCode(NOT_ROOM_HOST, () -> service.startGame(room.id(), "guest"));
        assertCode(PLAYERS_NOT_READY, () -> service.startGame(room.id(), "host"));
        service.setReady(room.id(), "host", true);
        service.setReady(room.id(), "guest", true);
        var started = service.startGame(room.id(), "host");
        assertEquals(RoomStatus.IN_GAME, started.status());
        assertEquals(0, started.gameState().tick());
        assertEquals(2, started.gameState().players().size());
        assertEquals(100, started.gameState().players().get("host").health());
        assertNotEquals(started.gameState().players().get("host").position(), started.gameState().players().get("guest").position());
        assertCode(ROOM_NOT_WAITING, () -> service.startGame(room.id(), "host"));
        assertFalse(service.disconnectPlayer(room.id(), "host").players().get(0).connected());
        assertNull(service.disconnectPlayer(room.id(), "guest"));
        assertCode(ROOM_NOT_FOUND, () -> service.findRoom(room.id()));
    }

    @Test
    void managesWaitingRoomAndImmutableSnapshots() {
        var original = service.createRoom(player("host"), 3);
        assertEquals(RoomStatus.WAITING, original.status());
        assertEquals("host", original.hostPlayerId());
        assertNull(original.gameState());
        service.joinRoom(original.id(), player("second"));
        service.joinRoom(original.id(), player("third"));
        var ready = service.setReady(original.id(), "second", true);
        assertTrue(ready.players().get(1).ready());
        assertFalse(service.setReady(original.id(), "second", false).players().get(1).ready());
        assertEquals(1, original.players().size());
        var transferred = service.leaveRoom(original.id(), "host");
        assertEquals("second", transferred.hostPlayerId());
        assertEquals("third", service.leaveRoom(original.id(), "second").hostPlayerId());
        assertNull(service.leaveRoom(original.id(), "third"));
        assertCode(ROOM_NOT_FOUND, () -> service.findRoom(original.id()));
        assertNotNull(service.createRoom(player("host"), 2));
    }

    @Test
    void rejectsInvalidOperationsWithoutChangingMembership() {
        assertCode(INVALID_ARGUMENT, () -> service.createRoom(player("host"), 1));
        assertCode(INVALID_ARGUMENT, () -> service.createRoom(player(" "), 2));
        var room = service.createRoom(player("host"), 2);
        assertCode(ROOM_NOT_FOUND, () -> service.joinRoom("missing", player("x")));
        assertCode(PLAYER_NOT_IN_ROOM, () -> service.setReady(room.id(), "x", true));
        assertCode(PLAYER_NOT_IN_ROOM, () -> service.leaveRoom(room.id(), "x"));
        assertCode(PLAYER_ALREADY_IN_ROOM, () -> service.joinRoom(room.id(), player("host")));
        service.joinRoom(room.id(), player("guest"));
        assertCode(ROOM_FULL, () -> service.joinRoom(room.id(), player("x")));
        assertEquals(2, service.findRoom(room.id()).players().size());
        assertNotNull(service.createRoom(player("x"), 2));
        assertCode(PLAYER_ALREADY_IN_ROOM, () -> service.createRoom(player("guest"), 2));
    }

    @Test
    void concurrentJoinsCannotExceedCapacity() throws Exception {
        var room = service.createRoom(player("host"), 2);
        List<Boolean> results = race(
                () -> service.joinRoom(room.id(), player("one")),
                () -> service.joinRoom(room.id(), player("two")));
        assertEquals(1, results.stream().filter(Boolean::booleanValue).count());
        assertEquals(2, service.findRoom(room.id()).players().size());
    }

    @Test
    void concurrentJoinsCannotPutPlayerInTwoRooms() throws Exception {
        var first = service.createRoom(player("host1"), 2);
        var second = service.createRoom(player("host2"), 2);
        List<Boolean> results = race(
                () -> service.joinRoom(first.id(), player("guest")),
                () -> service.joinRoom(second.id(), player("guest")));
        assertEquals(1, results.stream().filter(Boolean::booleanValue).count());
        assertEquals(3, service.findRoom(first.id()).players().size() + service.findRoom(second.id()).players().size());
    }

    private static void assertCode(RoomException.Code code, Runnable operation) {
        assertEquals(code, assertThrows(RoomException.class, operation::run).getCode());
    }

    private static List<Boolean> race(Runnable first, Runnable second) throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            Future<Boolean> a = executor.submit(() -> attempt(start, first));
            Future<Boolean> b = executor.submit(() -> attempt(start, second));
            start.countDown();
            return List.of(a.get(), b.get());
        } finally {
            executor.shutdownNow();
        }
    }

    private static boolean attempt(CountDownLatch start, Runnable operation) throws InterruptedException {
        start.await();
        try {
            operation.run();
            return true;
        } catch (RoomException e) {
            return false;
        }
    }
}
