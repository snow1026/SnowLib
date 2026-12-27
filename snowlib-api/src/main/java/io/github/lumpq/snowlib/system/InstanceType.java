package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 들어간 사람들만의 공간에서 단계를 진행하는 콘텐츠입니다. 던전, 보스전, 미니게임, 튜토리얼에 씁니다. yml에서는 {@code content/instances}에 정의합니다.
 *
 * <p>공간은 빈 월드 하나를 멀리 떨어진 자리로 나누어 만들며, 끝나면 사라집니다. Folia는 월드를 만들 수 없어 지원하지 않습니다.
 *
 * <p>설정: {@code name}, {@code structure}({@code structures/이름.nbt}) 또는 {@code platform}(size, block), {@code spawn}, {@code max-players}, {@code time-limit}, {@code lives},
 * {@code if}, {@code end-delay}, {@code start}, {@code success}, {@code fail}(플레이어마다 실행하는 효과), {@code stages}. 단계마다 {@code title}, {@code start}, {@code mobs}(mob, at, amount), {@code goals}, {@code clear}(나온 몹을 모두 잡기), {@code time}(버티기),
 * {@code end}, {@code next}
 */
public interface InstanceType extends SnowEntry {
    /**
     * ID로 인스턴스 종류를 가리킵니다.
     *
     * @param id ID 또는 짧은 이름
     * @return 항목
     */
    static InstanceType fromId(String id) { return SnowProvider.get().systems().entry(InstanceType.class, id); }

    /** {@return 정의된 모든 항목} */
    static List<InstanceType> all() { return SnowProvider.get().systems().entries(InstanceType.class); }

    /**
     * 코드로 인스턴스 종류를 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    static EntryBuilder<InstanceType> builder(Plugin plugin, String name) { return new EntryBuilder<>(plugin, InstanceType.class, name); }

    /**
     * 공간을 만들고 플레이어를 들여보냅니다.
     *
     * @param players 함께 들어갈 플레이어
     * @return 만든 인스턴스; 인원이 넘거나, 이미 다른 인스턴스에 있거나, 조건이 맞지 않으면 {@link IllegalStateException}으로 실패함
     */
    CompletableFuture<Instance> open(Collection<? extends Player> players);
}
