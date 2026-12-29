package io.github.lumpq.snowlib.hook;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;

/**
 * Geyser와 Floodgate로 접속한 Bedrock Edition 플레이어를 구분합니다.
 *
 * <pre>{@code
 * if (Bedrock.is(player)) player.sendMessage("화면의 버튼을 누르세요");
 * }</pre>
 *
 * <p>Floodgate가 이 서버에 설치되어 있으면 {@code SnowInput}, {@code SnowForm}, 대화의 선택지가 Bedrock의 화면으로 열립니다.
 * 리소스팩의 이미지는 보이지 않으므로 이미지 HUD, 글리프, GUI 배경은 빼고 보여 줍니다. yml에서는 {@code if: bedrock}으로 나눕니다.
 */
public final class Bedrock {
    private Bedrock() {}

    private static SnowHooks access() { return SnowProvider.get().hooks(); }

    /**
     * Bedrock Edition으로 접속했는지 확인합니다.
     *
     * @param player 플레이어
     * @return Geyser로 접속했으면 {@code true}
     */
    public static boolean is(Player player) { return access().bedrock(player.getUniqueId()); }

    /**
     * 접속한 기기를 구합니다.
     *
     * @param player 플레이어
     * @return {@code Android}, {@code iOS}, {@code Windows} 같은 이름; Floodgate가 없거나 Java Edition이면 빈 글
     */
    public static String device(Player player) { return access().device(player.getUniqueId()); }
}
