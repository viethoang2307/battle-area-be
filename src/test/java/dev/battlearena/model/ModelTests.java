package dev.battlearena.model;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ModelTests {
    @Test
    void aliveReflectsHealth() {
        assertTrue(new PlayerState("p1", new Position(0, 0), 0, 1, null).alive());
        assertFalse(new PlayerState("p1", new Position(0, 0), 0, 0, null).alive());
    }

    @Test
    void roomAndGameSnapshotsCopyCollections() {
        var player = new Player("p1", "Player", true, true);
        var state = new PlayerState("p1", new Position(0, 0), 0, 100, null);
        var players = new ArrayList<>(List.of(player));
        var states = new HashMap<>(Map.of(player.id(), state));
        var projectiles = new ArrayList<Projectile>();
        var game = new GameState("m1", GameStatus.RUNNING, 0, states, projectiles, null, "map1");
        var room = new Room("r1", player.id(), players, 2, RoomStatus.IN_GAME, game);

        players.clear();
        states.clear();
        projectiles.add(new Projectile("b1", "p1", new Position(0, 0), 0, 1, 10, 5));

        assertEquals(List.of(player), room.players());
        assertEquals(Map.of("p1", state), game.players());
        assertTrue(game.projectiles().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> room.players().clear());
        assertThrows(UnsupportedOperationException.class, () -> game.players().clear());
    }
}
