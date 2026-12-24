package io.github.lumpq.snowlib.pack.engine;

import java.util.SortedMap;

/**
 * 합칠 팩 하나를 한 버전 기준으로 펼친 파일들.
 *
 * @param name 우선순위 설정에서 쓰는 이름 (snowlib, plugin:이름, folder:파일)
 * @param files assets/ 아래 파일과 pack.png
 */
public record PackLayer(String name, SortedMap<String, byte[]> files) {}
