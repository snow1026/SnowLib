package io.github.lumpq.snowlib.perf;

import java.time.Duration;
import java.util.List;

/**
 * 성능을 잰 결과입니다.
 *
 * @param length 잰 시간
 * @param ticks 그동안 지난 틱
 * @param tps 초당 틱 수
 * @param mspt 서버가 한 틱을 처리하는 평균 시간(밀리초); 서버가 알려 주지 않으면 {@code -1}
 * @param sections 직접 쓴 시간이 긴 순서의 항목
 */
public record PerfReport(Duration length, long ticks, double tps, double mspt, List<Section> sections) {
    /**
     * 이름이 같은 작업을 모두 더한 것입니다.
     *
     * @param kind 종류. {@code task}, {@code event}, {@code command}, {@code gui}, {@code action}, {@code hud}, {@code ability}, {@code brain}, {@code mob} 등
     * @param name 무엇인지. 보통 플러그인 이름이나 콘텐츠의 ID가 들어 있음
     * @param async 서버의 틱과 관계없는 스레드에서 실행했는지
     * @param calls 실행한 횟수
     * @param total 안에서 실행한 다른 항목까지 더한 시간(밀리초)
     * @param self 다른 항목을 뺀, 직접 쓴 시간(밀리초)
     * @param max 가장 오래 걸린 한 번(밀리초)
     */
    public record Section(String kind, String name, boolean async, long calls, double total, double self, double max) {}

    /**
     * 한 틱마다 쓴 시간을 구합니다. 한 틱은 50밀리초입니다.
     *
     * @param section 항목
     * @return 한 틱의 평균(밀리초)
     */
    public double perTick(Section section) { return section.self() / Math.max(1, ticks); }

    /** {@return 라이브러리가 잰 모든 작업이 한 틱에 쓴 평균(밀리초). 비동기 작업은 빠짐} */
    public double perTick() { return sections.stream().filter(section -> !section.async()).mapToDouble(PerfReport.Section::self).sum() / Math.max(1, ticks); }
}
