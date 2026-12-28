package io.github.lumpq.snowlib.network;

import java.util.Map;

/**
 * 네트워크에 연결된 서버 하나입니다. 2초마다 새로 고쳐집니다.
 *
 * @param name 프록시에 등록한 이름
 * @param group 같은 역할의 서버를 묶는 이름
 * @param players 접속자 수
 * @param maxPlayers 최대 인원
 * @param open {@link Network#open(boolean)}으로 닫지 않았는지
 * @param tps 최근 초당 틱 수
 * @param properties {@link Network#property}로 알린 값
 */
public record NetworkServer(String name, String group, int players, int maxPlayers, boolean open, double tps, Map<String, String> properties) {
    /** {@return 자리가 있고 열려 있어 플레이어를 보낼 수 있는지} */
    public boolean joinable() { return open && players < maxPlayers; }

    /**
     * 서버가 알린 값을 읽습니다.
     *
     * @param key 이름
     * @param def 없을 때의 값
     * @return 값
     */
    public String property(String key, String def) { return properties.getOrDefault(key, def); }
}
