package io.github.lumpq.snowlib.ai;

import org.bukkit.event.HandlerList;
import org.bukkit.event.entity.EntityEvent;

/** {@link MobBrain}을 넣은 몹의 행동이 바뀌었을 때 호출됩니다. */
@SuppressWarnings("unused")
public final class MobStateEvent extends EntityEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Mind mind;
    private final String from;
    private final String to;

    /**
     * 이벤트를 만듭니다.
     *
     * @param mind 몹의 생각
     * @param from 이전 행동
     * @param to 새 행동
     */
    public MobStateEvent(Mind mind, String from, String to) {
        super(mind.mob());
        this.mind = mind;
        this.from = from;
        this.to = to;
    }

    /**
     * 몹의 생각을 반환합니다.
     *
     * @return 생각
     */
    public Mind getMind() { return mind; }

    /**
     * 이전 행동의 이름입니다.
     *
     * @return 이름
     */
    public String getFrom() { return from; }

    /**
     * 새 행동의 이름입니다.
     *
     * @return 이름
     */
    public String getTo() { return to; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /**
     * Bukkit이 쓰는 목록입니다.
     *
     * @return 핸들러 목록
     */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
