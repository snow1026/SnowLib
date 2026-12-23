package io.github.lumpq.snowlib.kotlin

import org.bukkit.event.Event
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.plugin.Plugin

/**
 * listener 클래스를 직접 선언하지 않고 Bukkit 이벤트 handler를 등록합니다.
 *
 * @receiver handler를 소유할 플러그인
 * @param priority Bukkit 이벤트 우선순위
 * @param ignoreCancelled 취소된 이벤트를 무시할지 여부
 * @param handler listener를 receiver로 사용하는 이벤트 callback
 * @return 수동 해제에 사용할 listener; [unregister]에 전달할 수 있음
 */
@Suppress("unused")
inline fun <reified E : Event> Plugin.listen(
    priority: EventPriority = EventPriority.NORMAL,
    ignoreCancelled: Boolean = false,
    noinline handler: Listener.(E) -> Unit,
): Listener {
    val listener = object : Listener {}
    server.pluginManager.registerEvent(
        E::class.java, listener, priority,
        { _, event -> if (event is E) listener.handler(event) },
        this, ignoreCancelled,
    )
    return listener
}

/** 이 listener에 연결된 Bukkit 이벤트 handler를 모두 해제합니다. */
fun Listener.unregister() = HandlerList.unregisterAll(this)
