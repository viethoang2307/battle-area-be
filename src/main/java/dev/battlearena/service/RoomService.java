package dev.battlearena.service;

import dev.battlearena.exception.RoomException;
import dev.battlearena.model.Player;
import dev.battlearena.model.PlayerState;
import dev.battlearena.model.Position;
import dev.battlearena.model.GameState;
import dev.battlearena.model.GameStatus;
import dev.battlearena.model.Room;
import dev.battlearena.model.RoomStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static dev.battlearena.exception.RoomException.Code.*;

/** Manages immutable room snapshots in memory. */
@Service
public class RoomService {
    private final Map<String, Room> rooms = new HashMap<>();
    private final Map<String, String> playerRooms = new HashMap<>();

    public synchronized Room createRoom(Player host, int maxPlayers) {
        validatePlayer(host);
        if (maxPlayers < 2) {
            throw new RoomException(INVALID_ARGUMENT, "Room capacity must be at least 2");
        }
        requireAvailable(host.id());
        String roomId;
        do {
            roomId = UUID.randomUUID().toString();
        } while (rooms.containsKey(roomId));
        Room room = new Room(roomId, host.id(), List.of(host), maxPlayers, RoomStatus.WAITING, null);
        rooms.put(roomId, room);
        playerRooms.put(host.id(), roomId);
        return room;
    }

    public synchronized Room findRoom(String roomId) {
        return requireRoom(roomId);
    }

    public synchronized Room joinRoom(String roomId, Player player) {
        validatePlayer(player);
        Room room = requireRoom(roomId);
        requireWaiting(room);
        requireAvailable(player.id());
        if (room.players().size() >= room.maxPlayers()) {
            throw new RoomException(ROOM_FULL, "Room is full");
        }
        List<Player> players = new ArrayList<>(room.players());
        players.add(player);
        Room updated = copyRoom(room, room.hostPlayerId(), players);
        rooms.put(roomId, updated);
        playerRooms.put(player.id(), roomId);
        return updated;
    }

    /** Returns the updated room, or null if its last player left and it was deleted. */
    public synchronized Room leaveRoom(String roomId, String playerId) {
        Room room = requireRoom(roomId);
        requireWaiting(room);
        int index = playerIndex(room, playerId);
        List<Player> players = new ArrayList<>(room.players());
        players.remove(index);
        playerRooms.remove(playerId);
        if (players.isEmpty()) {
            rooms.remove(roomId);
            return null;
        }
        String hostId = room.hostPlayerId().equals(playerId) ? players.get(0).id() : room.hostPlayerId();
        Room updated = copyRoom(room, hostId, players);
        rooms.put(roomId, updated);
        return updated;
    }

    public synchronized Room setReady(String roomId, String playerId, boolean ready) {
        Room room = requireRoom(roomId);
        requireWaiting(room);
        int index = playerIndex(room, playerId);
        List<Player> players = new ArrayList<>(room.players());
        Player player = players.get(index);
        players.set(index, new Player(player.id(), player.displayName(), ready, player.connected()));
        Room updated = copyRoom(room, room.hostPlayerId(), players);
        rooms.put(roomId, updated);
        return updated;
    }

    /** Starts a match on a provisional 1000 by 1000 map. */
    public synchronized Room startGame(String roomId, String playerId) {
        Room room = requireRoom(roomId);
        requireWaiting(room);
        playerIndex(room, playerId);
        if (!room.hostPlayerId().equals(playerId)) {
            throw new RoomException(NOT_ROOM_HOST, "Only the host can start the game");
        }
        if (room.players().size() < 2) {
            throw new RoomException(NOT_ENOUGH_PLAYERS, "At least two players are required");
        }
        if (room.players().stream().anyMatch(player -> !player.ready())) {
            throw new RoomException(PLAYERS_NOT_READY, "All players must be ready");
        }
        Map<String, PlayerState> states = new HashMap<>();
        for (int i = 0; i < room.players().size(); i++) {
            Player player = room.players().get(i);
            double angle = 2 * Math.PI * i / room.players().size();
            Position position = new Position(500 + 300 * Math.cos(angle), 500 + 300 * Math.sin(angle));
            states.put(player.id(), new PlayerState(player.id(), position, 0, 100, null));
        }
        GameState game = new GameState(UUID.randomUUID().toString(), GameStatus.RUNNING, 0,
                states, List.of(), null, "default");
        Room updated = new Room(room.id(), room.hostPlayerId(), room.players(), room.maxPlayers(), RoomStatus.IN_GAME, game);
        rooms.put(roomId, updated);
        return updated;
    }

    /** Removes a waiting player; during a match records disconnection without deciding its outcome. */
    public synchronized Room disconnectPlayer(String roomId, String playerId) {
        Room room = requireRoom(roomId);
        if (room.status() == RoomStatus.WAITING) return leaveRoom(roomId, playerId);
        int index = playerIndex(room, playerId);
        List<Player> players = new ArrayList<>(room.players());
        Player player = players.get(index);
        players.set(index, new Player(player.id(), player.displayName(), player.ready(), false));
        if (players.stream().noneMatch(Player::connected)) {
            rooms.remove(roomId);
            players.forEach(member -> playerRooms.remove(member.id()));
            return null;
        }
        Room updated = copyRoom(room, room.hostPlayerId(), players);
        rooms.put(roomId, updated);
        return updated;
    }

    private Room requireRoom(String roomId) {
        Room room = rooms.get(roomId);
        if (room == null) {
            throw new RoomException(ROOM_NOT_FOUND, "Room not found: " + roomId);
        }
        return room;
    }

    private static void validatePlayer(Player player) {
        if (player == null || player.id() == null || player.id().isBlank()
                || player.displayName() == null || player.displayName().isBlank()) {
            throw new RoomException(INVALID_ARGUMENT, "Player ID and display name are required");
        }
    }

    private void requireAvailable(String playerId) {
        if (playerRooms.containsKey(playerId)) {
            throw new RoomException(PLAYER_ALREADY_IN_ROOM, "Player is already in a room");
        }
    }

    private static void requireWaiting(Room room) {
        if (room.status() != RoomStatus.WAITING) {
            throw new RoomException(ROOM_NOT_WAITING, "Room is not waiting");
        }
    }

    private static int playerIndex(Room room, String playerId) {
        for (int i = 0; i < room.players().size(); i++) {
            if (room.players().get(i).id().equals(playerId)) {
                return i;
            }
        }
        throw new RoomException(PLAYER_NOT_IN_ROOM, "Player is not in this room");
    }

    private static Room copyRoom(Room room, String hostId, List<Player> players) {
        return new Room(room.id(), hostId, players, room.maxPlayers(), room.status(), room.gameState());
    }
}
