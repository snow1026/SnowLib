package io.github.lumpq.snowlib.pack;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 성공한 리소스팩 빌드의 결과입니다.
 *
 * @param time 빌드가 끝난 시각
 * @param files 버전별 결과 파일; 팩에 넣을 내용이 없었다면 빈 목록
 * @param counts 종류별로 포함된 개수; 없는 종류는 들어 있지 않음
 * @param warnings 건너뛰거나 바꾼 파일에 대한 설명
 * @param conflicts 여러 팩에 겹쳐 있어 우선순위로 하나를 고른 항목
 */
@SuppressWarnings("unused")
public record PackResult(Instant time, List<PackFile> files, Map<Kind, Integer> counts, List<String> warnings, List<String> conflicts) {
    /** 팩에 들어가는 내용의 종류입니다. */
    public enum Kind {
        /** 아이템 텍스처와 모델 */
        ITEM("아이템"),
        /** 모양을 바꾼 블록 */
        BLOCK("블록"),
        /** 노트블록으로 만든 새 블록 */
        CUSTOM_BLOCK("새 블록"),
        /** 입었을 때의 갑옷 */
        ARMOR("갑옷"),
        /** 몹 모델 */
        MOB("몹"),
        /** GUI 배경 */
        GUI("GUI"),
        /** 글자처럼 쓰는 이미지 */
        ICON("글리프"),
        /** 글꼴 파일 */
        FONT("글꼴"),
        /** 화면에 그리는 HUD */
        HUD("HUD"),
        /** 소리 */
        SOUND("소리"),
        /** 언어 파일 */
        LANGUAGE("언어"),
        /** 프레임을 바꾼 파티클 */
        PARTICLE("파티클"),
        /** 그대로 교체한 바닐라 텍스처 */
        VANILLA("바닐라 교체"),
        /** 셰이더 파일 */
        SHADER("셰이더");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        /**
         * 화면에 표시할 이름을 반환합니다.
         *
         * @return 한국어 이름
         */
        public String label() { return label; }
    }

    /**
     * 한 종류의 개수를 반환합니다.
     *
     * @param kind 조회할 종류
     * @return 포함된 개수; 없으면 0
     */
    public int count(Kind kind) { return counts.getOrDefault(kind, 0); }

    /**
     * 한 Minecraft 버전용 리소스팩 파일입니다.
     *
     * @param version 대상 Minecraft 버전
     * @param path zip 파일 경로
     * @param sha1 파일의 SHA-1(16진수 소문자)
     * @param size 파일 크기(바이트)
     */
    public record PackFile(String version, Path path, String sha1, long size) {}
}
