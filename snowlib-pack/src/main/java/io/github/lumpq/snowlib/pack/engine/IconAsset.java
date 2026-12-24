package io.github.lumpq.snowlib.pack.engine;

/**
 * 글자처럼 쓰는 작은 이미지.
 *
 * @param height 화면에 그릴 높이(픽셀). 너비는 비율대로 정해짐
 * @param ascent 글자 기준선에서 위로 올라가는 높이
 */
public record IconAsset(AssetId id, byte[] texture, int height, int ascent, String origin) {
    public static final int DEFAULT_HEIGHT = 9;
    public static final int DEFAULT_ASCENT = 8;
}
