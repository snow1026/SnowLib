package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.system.SnowEntry;

/** ID만 기억하고 쓸 때마다 정의를 찾는 항목. 설정을 다시 읽어도 계속 쓸 수 있음 */
abstract class BaseEntry implements SnowEntry {
    private final String id;

    BaseEntry(String id) {
        this.id = id;
    }

    /** 정의에 적은 이름. 없으면 null */
    abstract String name();

    @Override
    public String id() { return id; }

    @Override
    public String displayName() { return Systems.label(id, name()); }

    @Override
    public boolean equals(Object other) { return other instanceof BaseEntry entry && entry.getClass() == getClass() && entry.id.equals(id); }

    @Override
    public int hashCode() { return id.hashCode(); }

    @Override
    public String toString() { return id; }
}
