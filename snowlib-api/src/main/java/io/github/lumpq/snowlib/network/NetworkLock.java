package io.github.lumpq.snowlib.network;

/** 여러 서버 중 하나만 가질 수 있는 잠금입니다. 닫으면 다른 서버가 가질 수 있습니다. */
public interface NetworkLock extends AutoCloseable {
    /** {@return 잠금의 이름} */
    String name();

    /** 잠금을 풉니다. 이미 시간이 지나 다른 서버가 가졌다면 아무 일도 하지 않습니다. */
    @Override
    void close();
}
