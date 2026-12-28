package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 들어간 사람들만의 공간에서 단계를 진행하는 콘텐츠입니다. 던전, 보스전, 미니게임, 튜토리얼에 씁니다. yml에서는 {@code content/instances}에 정의합니다.
 *
 * <p>구조물과 방 배치에서는 {@code spawn}을 생략하면 {@code @spawn} 표지판에서 시작하고, 몹의 {@code at}에 좌표 대신 표식 이름을 적을 수 있습니다.
 *
 * <p>공간은 빈 월드 하나를 멀리 떨어진 자리로 나누어 만들며, 끝나면 사라집니다. Folia는 월드를 만들 수 없어 지원하지 않습니다.
 *
 * <p>설정: {@code name}, {@code structure}({@code structures/이름.nbt}), {@code layout}({@code content/layouts}의 방 배치) 또는 {@code platform}(size, block), {@code spawn}, {@code max-players}, {@code time-limit}, {@code lives},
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
    static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

    /**
     * 공간을 만들고 플레이어를 들여보냅니다.
     *
     * @param players 함께 들어갈 플레이어
     * @return 만든 인스턴스; 인원이 넘거나, 이미 다른 인스턴스에 있거나, 조건이 맞지 않으면 {@link IllegalStateException}으로 실패함
     */
    CompletableFuture<Instance> open(Collection<? extends Player> players);

    /** {@link InstanceType}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    final class Builder extends EntryBuilder<InstanceType, Builder> {
        private Builder(Plugin plugin, String name) { super(plugin, InstanceType.class, name); }

        /**
         * 표시할 이름을 정합니다.
         *
         * @param mini MiniMessage 이름
         * @return 이 builder
         */
        public Builder name(String mini) { return set("name", mini); }

        /**
         * 저장한 구조물로 공간을 만듭니다.
         *
         * @param name {@code /snowlib structure}로 저장한 이름
         * @return 이 builder
         */
        public Builder structure(String name) { return set("structure", name); }

        /**
         * 방을 이어 매번 다른 공간을 만듭니다.
         *
         * @param id {@code content/layouts}의 ID
         * @return 이 builder
         */
        public Builder layout(String id) { return set("layout", id); }

        /**
         * 구조물 대신 평평한 바닥을 만듭니다.
         *
         * @param size 한 변의 길이
         * @param block 바닥 블록
         * @return 이 builder
         */
        public Builder platform(int size, String block) { return set("platform.size", size).set("platform.block", block); }

        /**
         * 들어오는 자리를 정합니다.
         *
         * @param x 공간 안의 X
         * @param y 공간 안의 Y
         * @param z 공간 안의 Z
         * @return 이 builder
         */
        public Builder spawn(double x, double y, double z) { return list("spawn", x, y, z); }

        /**
         * 최대 인원을 정합니다.
         *
         * @param count 최대 인원
         * @return 이 builder
         */
        public Builder maxPlayers(int count) { return set("max-players", count); }

        /**
         * 제한 시간을 정합니다.
         *
         * @param time 제한 시간
         * @return 이 builder
         */
        public Builder timeLimit(Duration time) { return set("time-limit", time); }

        /**
         * 함께 쓰는 목숨을 정합니다.
         *
         * @param count 목숨. 정하지 않으면 제한 없음
         * @return 이 builder
         */
        public Builder lives(int count) { return set("lives", count); }

        /**
         * 들어올 수 있는 조건을 정합니다.
         *
         * @param condition yml의 {@code if}와 같은 조건
         * @return 이 builder
         */
        public Builder condition(String condition) { return set("if", condition); }

        /**
         * 단계를 추가합니다. 부른 순서대로 이어집니다.
         *
         * @param key 단계의 이름
         * @param settings yml의 단계와 같은 설정
         * @return 이 builder
         */
        public Builder stage(String key, java.util.Map<String, ?> settings) { return set("stages." + key, settings); }

        /**
         * 시작할 때 플레이어마다 실행합니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onStart(Effect... effects) { return effects("start", effects); }

        /**
         * 성공하면 플레이어마다 실행합니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onSuccess(Effect... effects) { return effects("success", effects); }

        /**
         * 실패하면 플레이어마다 실행합니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onFail(Effect... effects) { return effects("fail", effects); }
    }
}
