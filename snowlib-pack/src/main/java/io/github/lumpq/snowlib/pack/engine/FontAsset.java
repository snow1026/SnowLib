package io.github.lumpq.snowlib.pack.engine;

/** TTF 또는 OTF 글꼴 파일 */
public record FontAsset(AssetId id, String extension, byte[] data, double size, double oversample, double shiftX, double shiftY, String origin) {}
