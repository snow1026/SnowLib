package io.github.lumpq.snowlib.action;

/**
 * ActionRegistry에 저장되는 이름과 실행 callback의 쌍입니다.
 *
 * @param name registry에서 사용하는 action 이름
 * @param action 이름이 실행될 때 호출할 callback
 */
public record SnowActionEntry(String name, SnowAction action) {}
