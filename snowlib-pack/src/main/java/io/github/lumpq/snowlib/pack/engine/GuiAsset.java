package io.github.lumpq.snowlib.pack.engine;

/** GUI 배경 이미지. x, y는 창의 왼쪽 위 모서리 기준 픽셀 */
public record GuiAsset(AssetId id, byte[] texture, int x, int y, String origin) {}
