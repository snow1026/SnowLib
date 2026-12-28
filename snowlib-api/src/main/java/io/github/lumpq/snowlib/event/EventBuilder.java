package io.github.lumpq.snowlib.event;

import org.bukkit.entity.Entity;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryInteractEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerEvent;

import java.time.Duration;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Bukkit 이벤트를 람다 handler에 연결하기 위한 설정 builder입니다.
 *
 * <p>최종적으로 {@link #handle(Consumer)}를 호출해야 구독이 등록됩니다. 등록된 handler는 소유 플러그인에 연결됩니다.
 *
 * @param <E> 수신할 Bukkit 이벤트 타입
 */
@SuppressWarnings("unused")
public interface EventBuilder<E extends Event> {
    /**
     * Bukkit 우선순위를 지정합니다.
     *
     * @param priority 이벤트 실행 우선순위
     * @return fluent builder
     */
    EventBuilder<E> priority(EventPriority priority);

    /**
     * 취소된 이벤트를 받지 않도록 설정합니다.
     *
     * @return fluent builder
     */
    EventBuilder<E> ignoreCancelled();

    /**
     * handler 호출 전에 적용할 조건을 추가합니다. 여러 조건은 모두 참이어야 handler를 실행합니다.
     *
     * @param filter 이벤트를 받을지 판별하는 조건; {@code false}이면 이번 이벤트를 건너뜀
     * @return fluent builder
     */
    EventBuilder<E> filter(Predicate<E> filter);

    /**
     * handler가 처음 실행되기 직전에 구독을 해제하도록 설정합니다.
     *
     * @return fluent builder
     */
    EventBuilder<E> once();

    /**
     * 정한 횟수만 받고 구독을 해제합니다. 조건에 맞지 않아 건너뛴 이벤트는 세지 않습니다.
     *
     * @param times 받을 횟수
     * @return fluent builder
     */
    EventBuilder<E> limit(int times);

    /**
     * 시간이 지나면 구독을 해제합니다.
     *
     * @param time {@link #handle}을 부른 뒤의 시간
     * @return fluent builder
     */
    EventBuilder<E> expire(Duration time);

    /**
     * 정한 엔티티와 관련된 이벤트만 받습니다. 플레이어, 엔티티, 블록을 다룬 플레이어, 인벤토리를 누른 사람을 확인합니다.
     *
     * @param entity 엔티티나 플레이어
     * @return fluent builder
     */
    default EventBuilder<E> of(Entity entity) {
        return filter(event -> switch (event) {
            case PlayerEvent player -> player.getPlayer().equals(entity);
            case EntityEvent other -> other.getEntity().equals(entity);
            case BlockBreakEvent block -> block.getPlayer().equals(entity);
            case BlockPlaceEvent block -> block.getPlayer().equals(entity);
            case InventoryInteractEvent click -> click.getWhoClicked().equals(entity);
            case InventoryCloseEvent close -> close.getPlayer().equals(entity);
            case InventoryOpenEvent open -> open.getPlayer().equals(entity);
            default -> false;
        });
    }

    /**
     * 이벤트 handler를 등록합니다.
     *
     * @param handler 이벤트 처리 함수
     * @return 구독을 수동 해제하고 활성 여부를 확인할 수 있는 handle
     */
    EventSubscription handle(Consumer<E> handler);
}
