package io.github.lumpq.snowlib.test;

import org.bukkit.Location;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.BlockDisplayMock;
import org.mockbukkit.mockbukkit.entity.EntityMock;
import org.mockbukkit.mockbukkit.entity.ItemDisplayMock;
import org.mockbukkit.mockbukkit.entity.TextDisplayMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import java.util.UUID;
import java.util.function.Consumer;

/** MockBukkit의 Display에 없는 보는 방향 설정을 채운 월드. 피해 숫자, 홀로그램, 소품이 모두 씀 */
final class TestWorld extends WorldMock {
    private final ServerMock server;

    TestWorld(ServerMock server) {
        this.server = server;
        setName("world");
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends Entity> T spawn(Location location, Class<T> type, Consumer<? super T> function, CreatureSpawnEvent.SpawnReason reason, boolean randomize, boolean event) {
        EntityMock display = type == TextDisplay.class ? new Text(server) : type == ItemDisplay.class ? new Item(server) : type == BlockDisplay.class ? new Block(server) : null;
        if (display == null) return super.spawn(location, type, function, reason, randomize, event);
        display.setLocation(location);
        if (function != null) function.accept((T) display);
        server.registerEntity(display);
        return (T) display;
    }

    private static final class Text extends TextDisplayMock {
        private Billboard billboard = Billboard.FIXED;

        Text(ServerMock server) { super(server, UUID.randomUUID()); }

        @Override public Billboard getBillboard() { return billboard; }

        @Override public void setBillboard(Billboard value) { billboard = value; }
    }

    private static final class Item extends ItemDisplayMock {
        private Billboard billboard = Billboard.FIXED;

        Item(ServerMock server) { super(server, UUID.randomUUID()); }

        @Override public Billboard getBillboard() { return billboard; }

        @Override public void setBillboard(Billboard value) { billboard = value; }
    }

    private static final class Block extends BlockDisplayMock {
        private Billboard billboard = Billboard.FIXED;

        Block(ServerMock server) { super(server, UUID.randomUUID()); }

        @Override public Billboard getBillboard() { return billboard; }

        @Override public void setBillboard(Billboard value) { billboard = value; }
    }
}
