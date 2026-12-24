package io.github.lumpq.snowlib.pack;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

/**
 * 성공한 리소스팩 빌드의 결과입니다.
 *
 * @param time 빌드가 끝난 시각
 * @param files 버전별 결과 파일; 팩에 넣을 내용이 없었다면 빈 목록
 * @param items 포함된 아이템 수
 * @param guis 포함된 GUI 이미지 수
 * @param blocks 모양을 바꾼 블록 모델 수
 * @param armors 포함된 갑옷 수
 * @param mobs 포함된 몹 모델 수
 * @param replaced 그대로 교체한 바닐라 텍스처 수
 * @param warnings 건너뛰거나 바꾼 파일에 대한 설명
 * @param conflicts 여러 팩에 겹쳐 있어 우선순위로 하나를 고른 항목
 */
public record PackResult(Instant time, List<PackFile> files, int items, int guis, int blocks, int armors, int mobs, int replaced,
                         List<String> warnings, List<String> conflicts) {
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
