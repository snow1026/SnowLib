package io.github.lumpq.snowlib.lookup;

import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;

import java.util.List;
import java.util.Optional;

/**
 * 서버 버전마다 조회 방식이 다른 게임 데이터를 같은 방법으로 찾는 API입니다.
 * {@link io.github.lumpq.snowlib.Snow#lookup()}으로 얻습니다.
 *
 * <p>{@link Sound}와 {@link Attribute}는 1.21.3에서 enum이 아닌 registry 타입으로 바뀌었습니다. 여러 버전을
 * 지원하는 플러그인은 {@code valueOf}나 상수를 직접 쓰는 대신 이 API로 조회하세요.
 *
 * <p>서버에 맞는 버전 모듈을 불러오지 못하면 조회 결과는 항상 비어 있습니다.
 */
public interface GameLookup {
    /**
     * 이름으로 소리를 찾습니다. 대소문자는 구분하지 않습니다.
     *
     * @param name {@code ui.button.click}, {@code minecraft:ui.button.click} 또는 {@code UI_BUTTON_CLICK} 형식
     * @return 찾은 소리; 없으면 빈 Optional
     */
    Optional<Sound> sound(String name);

    /**
     * 이름으로 속성을 찾습니다. 대소문자는 구분하지 않습니다.
     *
     * @param name {@code attack_damage}, {@code generic.attack_damage} 또는 {@code minecraft:attack_damage} 형식
     * @return 찾은 속성; 없으면 빈 Optional
     */
    Optional<Attribute> attribute(String name);

    /**
     * 서버의 모든 소리 key를 반환합니다. 자동완성 후보로 쓸 수 있습니다.
     *
     * <p>namespace 포함 여부는 서버 버전에 따라 다르지만, 어느 형식이든 {@link #sound(String)}에 다시 전달할 수 있습니다.
     *
     * @return 소리 key 목록
     */
    List<String> soundKeys();

    /**
     * 서버의 모든 속성 key를 반환합니다. 자동완성 후보로 쓸 수 있습니다.
     *
     * <p>namespace 포함 여부는 서버 버전에 따라 다르지만, 어느 형식이든 {@link #attribute(String)}에 다시 전달할 수 있습니다.
     *
     * @return 속성 key 목록
     */
    List<String> attributeKeys();
}
