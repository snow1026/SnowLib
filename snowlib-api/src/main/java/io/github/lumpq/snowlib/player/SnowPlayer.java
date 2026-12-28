package io.github.lumpq.snowlib.player;

import io.github.lumpq.snowlib.combat.Combat;
import io.github.lumpq.snowlib.combat.Control;
import io.github.lumpq.snowlib.combat.Modifier;
import io.github.lumpq.snowlib.pack.PackSound;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.system.Ability;
import io.github.lumpq.snowlib.system.Currency;
import io.github.lumpq.snowlib.system.Gauge;
import io.github.lumpq.snowlib.system.Group;
import io.github.lumpq.snowlib.system.GroupType;
import io.github.lumpq.snowlib.system.Objective;
import io.github.lumpq.snowlib.system.Stat;
import io.github.lumpq.snowlib.system.Status;
import io.github.lumpq.snowlib.system.Track;
import io.github.lumpq.snowlib.command.GameArguments;
import io.github.lumpq.snowlib.display.Hud;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 플레이어에게 자주 하는 일을 이어서 적습니다. 모든 동작은 바로 실행됩니다.
 *
 * <pre>{@code
 * SnowPlayer.of(player)
 *         .title("<gold>레벨 업!", "<yellow><level>레벨이 되었습니다", Map.of("level", level))
 *         .sound("entity.player.levelup")
 *         .give("diamond", 3)
 *         .money("gold", 500)
 *         .heal();
 * }</pre>
 *
 * <p>{@code stat}, {@code money}처럼 구성 요소를 쓰는 메서드는 그 항목이 정의되어 있어야 합니다. 그 플레이어를 다룰 수 있는 스레드에서 부르세요.
 *
 * @param player 실제 플레이어
 */
public record SnowPlayer(Player player) {
    /**
     * 플레이어를 감쌉니다.
     *
     * @param player 플레이어
     * @return 감싼 플레이어
     */
    public static SnowPlayer of(Player player) { return new SnowPlayer(player); }

    /** {@return 접속한 모든 플레이어} */
    public static List<SnowPlayer> all() { return Bukkit.getOnlinePlayers().stream().map(player -> new SnowPlayer(player)).toList(); }

    // ---- 보여 주기 ----
    /**
     * 채팅으로 글을 보냅니다.
     *
     * @param mini MiniMessage 글
     * @return 이 플레이어
     */
    public SnowPlayer message(String mini) { return message(mini, Map.of()); }

    /**
     * 값을 넣어 채팅으로 글을 보냅니다. 값의 태그는 글자 그대로 보입니다.
     *
     * @param mini MiniMessage 글
     * @param values {@code <이름>}에 넣을 값
     * @return 이 플레이어
     */
    public SnowPlayer message(String mini, Map<String, ?> values) {
        SnowText.of(mini).with(values).send(player);
        return this;
    }

    /**
     * 액션바에 글을 보여 줍니다.
     *
     * @param mini MiniMessage 글
     * @return 이 플레이어
     */
    public SnowPlayer actionBar(String mini) {
        SnowText.of(mini).actionBar(player);
        return this;
    }

    /**
     * 화면 가운데에 제목을 보여 줍니다.
     *
     * @param title MiniMessage 제목
     * @param subtitle MiniMessage 부제목
     * @return 이 플레이어
     */
    public SnowPlayer title(String title, String subtitle) { return title(title, subtitle, Map.of()); }

    /**
     * 값을 넣어 제목을 보여 줍니다.
     *
     * @param title MiniMessage 제목
     * @param subtitle MiniMessage 부제목
     * @param values {@code <이름>}에 넣을 값
     * @return 이 플레이어
     */
    public SnowPlayer title(String title, String subtitle, Map<String, ?> values) {
        SnowText.of(title).with(values).title(player, SnowText.of(subtitle).with(values));
        return this;
    }

    /**
     * 소리를 들려줍니다.
     *
     * @param name 바닐라 이름이나 리소스팩 소리의 ID
     * @return 이 플레이어
     */
    public SnowPlayer sound(String name) { return sound(name, 1, 1); }

    /**
     * 크기와 높이를 정해 소리를 들려줍니다.
     *
     * @param name 바닐라 이름이나 리소스팩 소리의 ID
     * @param volume 크기
     * @param pitch 높이. 0.5~2
     * @return 이 플레이어
     */
    public SnowPlayer sound(String name, double volume, double pitch) {
        Sound sound = GameArguments.findSound(name);
        if (sound != null) player.playSound(player.getLocation(), sound, (float) volume, (float) pitch);
        else PackSound.fromId(name).play(player, (float) volume, (float) pitch);
        return this;
    }

    /**
     * HUD를 켜거나 끕니다.
     *
     * @param id HUD의 ID
     * @param show 켤지 여부
     * @return 이 플레이어
     */
    public SnowPlayer hud(String id, boolean show) {
        if (show) Hud.fromId(id).show(player);
        else Hud.fromId(id).hide(player);
        return this;
    }

    // ---- 몸 ----
    /**
     * 체력을 모두 채우고 불을 끕니다.
     *
     * @return 이 플레이어
     */
    public SnowPlayer heal() {
        if (!player.isDead()) player.setHealth(Combat.maxHealth(player));
        player.setFireTicks(0);
        return this;
    }

    /**
     * 체력을 회복합니다.
     *
     * @param amount 회복할 양
     * @return 이 플레이어
     */
    public SnowPlayer heal(double amount) {
        Combat.heal(player, amount);
        return this;
    }

    /**
     * 배고픔을 채웁니다.
     *
     * @return 이 플레이어
     */
    public SnowPlayer feed() {
        player.setFoodLevel(20);
        player.setSaturation(20);
        player.setExhaustion(0);
        return this;
    }

    /**
     * 바닐라 효과를 줍니다.
     *
     * @param type 효과
     * @param time 지속 시간
     * @param level 1부터 시작하는 단계
     * @return 이 플레이어
     */
    public SnowPlayer effect(PotionEffectType type, Duration time, int level) {
        player.addPotionEffect(new PotionEffect(type, (int) (time.toMillis() / 50), Math.max(0, level - 1)));
        return this;
    }

    /**
     * 행동을 빼앗습니다.
     *
     * @param control 효과
     * @param time 지속 시간
     * @return 이 플레이어
     */
    public SnowPlayer control(Control control, Duration time) {
        Combat.control(player, control, time, null);
        return this;
    }

    /**
     * 전투 수치를 잠시 바꿉니다.
     *
     * @param modifier 바꿀 수치
     * @param percent 더할 퍼센트
     * @param time 지속 시간
     * @return 이 플레이어
     */
    public SnowPlayer modify(Modifier modifier, double percent, Duration time) {
        Combat.modify(player, modifier, percent, time);
        return this;
    }

    /**
     * 보호막을 줍니다.
     *
     * @param amount 막을 피해
     * @param time 지속 시간
     * @return 이 플레이어
     */
    public SnowPlayer shield(double amount, Duration time) {
        Combat.shield(player, amount, time);
        return this;
    }

    /**
     * 옮깁니다.
     *
     * @param plugin 소유 플러그인
     * @param to 도착할 위치
     * @return 성공 여부
     */
    public CompletableFuture<Boolean> teleport(Plugin plugin, Location to) { return SnowScheduler.of(plugin).teleport(player, to); }

    // ---- 아이템 ----
    /**
     * 아이템을 줍니다. 자리가 없으면 발밑에 떨어집니다.
     *
     * @param id 바닐라 이름이나 커스텀 ID
     * @param amount 개수
     * @return 이 플레이어
     */
    public SnowPlayer give(String id, int amount) {
        Items.give(player, id, amount);
        return this;
    }

    /**
     * 아이템을 줍니다. 자리가 없으면 발밑에 떨어집니다.
     *
     * @param items 줄 아이템
     * @return 이 플레이어
     */
    public SnowPlayer give(ItemStack... items) {
        Items.give(player, items);
        return this;
    }

    /**
     * 아이템을 셉니다.
     *
     * @param id 바닐라 이름이나 커스텀 ID
     * @return 가진 개수
     */
    public int count(String id) { return Items.count(player.getInventory(), Items.is(id)); }

    /**
     * 아이템을 뺍니다. 모자라면 하나도 빼지 않습니다.
     *
     * @param id 바닐라 이름이나 커스텀 ID
     * @param amount 개수
     * @return 뺐으면 {@code true}
     */
    public boolean take(String id, int amount) { return Items.take(player.getInventory(), Items.is(id), amount); }

    // ---- 구성 요소 ----
    /**
     * 능력치를 읽습니다.
     *
     * @param id 능력치의 이름
     * @return 최종 값
     */
    public double stat(String id) { return Stat.fromId(id).value(player); }

    /**
     * 게이지를 읽습니다.
     *
     * @param id 게이지의 이름
     * @return 현재 값
     */
    public double gauge(String id) { return Gauge.fromId(id).value(player); }

    /**
     * 게이지를 채우거나 줄입니다.
     *
     * @param id 게이지의 이름
     * @param amount 더할 값
     * @return 이 플레이어
     */
    public SnowPlayer gauge(String id, double amount) {
        Gauge.fromId(id).add(player, amount);
        return this;
    }

    /**
     * 상태를 겁니다.
     *
     * @param id 상태의 이름
     * @return 이 플레이어
     */
    public SnowPlayer status(String id) {
        Status.fromId(id).apply(player, null);
        return this;
    }

    /**
     * 가진 돈을 읽습니다.
     *
     * @param currency 재화의 이름
     * @return 가진 양
     */
    public double money(String currency) { return Currency.fromId(currency).balance(player); }

    /**
     * 돈을 줍니다. 빼려면 {@link #pay}를 쓰세요.
     *
     * @param currency 재화의 이름
     * @param amount 0보다 큰 양
     * @return 이 플레이어
     */
    public SnowPlayer money(String currency, double amount) {
        Currency.fromId(currency).give(player, amount, "give");
        return this;
    }

    /**
     * 돈을 냅니다.
     *
     * @param currency 재화의 이름
     * @param amount 낼 양
     * @return 냈으면 {@code true}; 모자라면 그대로 두고 {@code false}
     */
    public boolean pay(String currency, double amount) { return Currency.fromId(currency).take(player, amount, "pay"); }

    /**
     * 트랙의 레벨을 읽습니다.
     *
     * @param track 트랙의 이름
     * @return 현재 레벨
     */
    public int level(String track) { return Track.fromId(track).level(player); }

    /**
     * 트랙의 경험치를 줍니다.
     *
     * @param track 트랙의 이름
     * @param amount 경험치
     * @return 이 플레이어
     */
    public SnowPlayer xp(String track, double amount) {
        Track.fromId(track).addXp(player, amount);
        return this;
    }

    /**
     * 기술을 씁니다.
     *
     * @param ability 기술의 이름
     * @return 시전 결과
     */
    public Ability.Result cast(String ability) { return Ability.fromId(ability).cast(player); }

    /**
     * 목표를 시작합니다.
     *
     * @param objective 목표의 이름
     * @return 시작했으면 {@code true}
     */
    public boolean start(String objective) { return Objective.fromId(objective).start(player); }

    /**
     * 들어간 그룹을 찾습니다.
     *
     * @param type 그룹 종류의 이름
     * @return 그룹; 없으면 {@code null}
     */
    public Group group(String type) { return GroupType.fromId(type).of(player); }

    // ---- 확인 ----
    /**
     * 최근에 싸웠는지 확인합니다.
     *
     * @param window 전투로 볼 시간
     * @return 싸웠으면 {@code true}
     */
    public boolean inFight(Duration window) { return Combat.inFight(player, window); }

    /**
     * 가까이 있는지 확인합니다.
     *
     * @param at 위치
     * @param distance 거리
     * @return 같은 월드에서 그 거리 안이면 {@code true}
     */
    public boolean near(Location at, double distance) { return player.getWorld().equals(at.getWorld()) && player.getLocation().distanceSquared(at) <= distance * distance; }
}
