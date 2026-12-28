package io.github.lumpq.snowlib.content;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** 대화의 페이지를 보여 주기 직전에 호출됩니다. 취소하면 대화가 거기서 끝납니다. */
@SuppressWarnings("unused")
public final class DialoguePageEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Dialogue dialogue;
    private final String page;
    private final Entity speaker;
    private boolean cancelled;

    /**
     * 이벤트를 만듭니다.
     *
     * @param player 플레이어
     * @param dialogue 대화
     * @param page 보여 줄 페이지
     * @param speaker 말하는 엔티티; 없으면 {@code null}
     */
    public DialoguePageEvent(Player player, Dialogue dialogue, String page, Entity speaker) {
        super(player);
        this.dialogue = dialogue;
        this.page = page;
        this.speaker = speaker;
    }

    /** {@return 대화} */
    public Dialogue getDialogue() { return dialogue; }

    /** {@return 보여 줄 페이지} */
    public String getPage() { return page; }

    /** {@return 말하는 엔티티; 없으면 {@code null}} */
    public Entity getSpeaker() { return speaker; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return Bukkit이 쓰는 핸들러 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
