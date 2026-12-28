package io.github.lumpq.snowlib.fx;

import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.WorldBorder;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 플레이어의 화면에만 보이는 연출입니다. 리소스팩이 없어도 됩니다.
 *
 * <pre>{@code
 * Screen.shake(plugin, player, Duration.ofMillis(400));            // 흔들림
 * Screen.vignette(plugin, player, 0.8, Duration.ofSeconds(1));     // 가장자리가 붉어짐
 * Screen.type(plugin, player, "<gold>", "어둠이 깨어났다", Duration.ofMillis(80), Sound.UI_BUTTON_CLICK);
 * }</pre>
 */
public final class Screen {
    private static final double FAR = 5.9e7;
    private static final Map<UUID, Long> BORDERS = new ConcurrentHashMap<>();

    private Screen() {}

    /**
     * 화면을 흔듭니다. 맞았을 때의 기울임을 여러 방향으로 보여 주며, 피해는 주지 않습니다. 접근성 설정에서 피해 기울임을 끈 플레이어에게는 보이지 않습니다.
     *
     * @param plugin 소유 플러그인
     * @param player 플레이어
     * @param time 흔들 시간
     * @return 멈출 수 있는 작업
     */
    public static SnowTask shake(Plugin plugin, Player player, Duration time) {
        return SnowScheduler.of(plugin).entity(player).during(time, 2, progress -> player.playHurtAnimation(ThreadLocalRandom.current().nextInt(360)), () -> {});
    }

    /**
     * 화면 가장자리를 붉게 물들였다가 서서히 되돌립니다. 잠시 그 플레이어의 월드 경계를 바꾸며, 월드의 경계는 건드리지 않습니다.
     *
     * @param plugin 소유 플러그인
     * @param player 플레이어
     * @param strength 0~1의 진하기
     * @param time 사라질 때까지의 시간
     */
    public static void vignette(Plugin plugin, Player player, double strength, Duration time) {
        long mine = System.nanoTime();
        BORDERS.put(player.getUniqueId(), mine);
        WorldBorder border = Bukkit.createWorldBorder();
        border.setCenter(0, 0);
        border.setSize(FAR);
        SnowScheduler.of(plugin).entity(player).during(time, 2, progress -> {
            if (!Long.valueOf(mine).equals(BORDERS.get(player.getUniqueId()))) return; // 새 연출이 시작됨
            double red = Math.clamp(strength, 0, 1) * (1 - progress);
            double left = FAR / 2 - Math.max(Math.abs(player.getLocation().getX()), Math.abs(player.getLocation().getZ()));
            border.setWarningDistance((int) Math.min(Integer.MAX_VALUE, red <= 0 ? 0 : left / Math.max(0.02, 1 - red))); // 가까울수록 붉어지는 비율 = 1 - 거리 / 경고 거리
            player.setWorldBorder(border);
        }, () -> {
            if (BORDERS.remove(player.getUniqueId(), mine)) player.setWorldBorder(null);
        });
    }

    /**
     * 화면을 어둡게 가립니다. 순간이동을 숨기는 데 씁니다.
     *
     * @param player 플레이어
     * @param time 가릴 시간
     */
    public static void blind(Player player, Duration time) {
        player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, (int) (time.toMillis() / 50) + 20, 0, false, false, false)); // 마지막 1초는 걷히는 중
    }

    /**
     * 부제목에 글자를 한 자씩 적습니다.
     *
     * @param plugin 소유 플러그인
     * @param player 플레이어
     * @param style 글 앞에 붙일 MiniMessage 태그. 예: {@code <gold>}
     * @param text 태그가 없는 글
     * @param each 한 글자마다의 시간
     * @param sound 글자마다 들릴 소리; {@code null}이면 없음
     * @return 멈출 수 있는 작업
     */
    public static SnowTask type(Plugin plugin, Player player, String style, String text, Duration each, Sound sound) {
        int[] shown = {0};
        int[] letters = text.codePoints().toArray();
        return SnowScheduler.of(plugin).entity(player).runTimer(1, Math.max(1, each.toMillis() / 50), task -> {
            if (shown[0] >= letters.length) {
                task.cancel();
                return;
            }
            shown[0]++;
            SnowText.of("").title(player, SnowText.of(style + SnowText.escape(new String(letters, 0, shown[0]))), 0, 50, 10);
            if (sound != null && !Character.isWhitespace(letters[shown[0] - 1])) player.playSound(player.getLocation(), sound, 0.5f, 1.4f);
        });
    }
}
