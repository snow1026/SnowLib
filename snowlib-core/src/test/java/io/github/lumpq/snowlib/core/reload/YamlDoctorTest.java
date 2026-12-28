package io.github.lumpq.snowlib.core.reload;

import io.github.lumpq.snowlib.core.util.Suggest;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 실제 파서의 오류를 줄 번호와 고치는 방법으로 바꾸는지 */
class YamlDoctorTest {
    private static void says(String yaml, int line, String part) {
        String error = assertThrows(InvalidConfigurationException.class, () -> new YamlConfiguration().loadFromString(yaml)).getMessage();
        String told = YamlDoctor.explain(yaml, error);
        assertTrue(told.startsWith(line + "번째 줄") && told.contains(part), told + "\n--- 원래 글\n" + error);
    }

    @Test
    void explains() {
        says("boss:\n  type: zombie\n\tname: a\n", 3, "탭");
        says("boss:\n  name: 'It's me'\n  type: zombie\n", 2, "");
        says("boss:\n  name: \"abc\n  type: zombie\n", 2, "따옴표");
        says("boss:\n  name: a: b\n", 2, "값을 따옴표로");
        says("boss:\n  name a\n  type: zombie\n", 2, "':'");
        says("boss:\n  name: %player%\n", 2, "따옴표로");
        says("boss:\n  name: @x\n", 2, "따옴표로");
        says("boss:\n  drops: [a, b\n  type: zombie\n", 2, "");
        says("boss:\n    type: zombie\n  name: a\n", 3, "들여쓰기");
    }

    @Test
    void locates() {
        String yaml = "one:\n  type: zombie\ntwo:\n  type: zombi\n  brain:\n    detct: 5\n    attack: {every: 0.01s}\n";
        assertEquals(4, YamlDoctor.locate(yaml, "two", "몹으로 쓸 수 없는 종류: zombi"));
        assertEquals(6, YamlDoctor.locate(yaml, "two", "brain에 'detct'은(는) 쓸 수 없습니다. 혹시 'detect'인가요?"));
        assertEquals(7, YamlDoctor.locate(yaml, "two", "every은(는) 0.5초 이상이어야 합니다."));
        assertEquals(3, YamlDoctor.locate(yaml, "two", "알 수 없음"));
        assertEquals(0, YamlDoctor.locate(yaml, "three", "x"));
        assertEquals(1, YamlDoctor.duplicates("a: 1\nb:\n  a: 1\na: 2\n").size());
    }

    @Test
    void suggests() {
        List<String> names = List.of("detect", "attack", "patrol", "zombie");
        assertEquals("detect", Suggest.closest("detct", names));
        assertEquals("attack", Suggest.closest("atatck", names));
        assertEquals("zombie", Suggest.closest("ZOMBI", names));
        assertNull(Suggest.closest("diamond", names));
    }
}
