package io.github.lumpq.snowlib.network;

import java.util.UUID;

/**
 * 네트워크의 어느 서버에든 접속해 있는 플레이어입니다.
 *
 * @param id UUID
 * @param name 이름
 * @param server 접속한 서버의 이름
 */
public record NetworkPlayer(UUID id, String name, String server) {}
