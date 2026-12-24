package io.github.lumpq.snowlib.pack.engine;

/** 착용한 갑옷의 텍스처. 없는 부분은 null */
public record ArmorAsset(AssetId id, byte[] body, byte[] leggings, byte[] wings, String origin) {
    /** 겉날개는 갑옷과 다른 정의를 사용함 */
    public static AssetId wings(AssetId armor) { return new AssetId(armor.namespace(), armor.path() + "_wings"); }
}
