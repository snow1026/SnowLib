package io.github.lumpq.snowlib.pack;

/** 파일 경로에서 텍스처 이름을 만드는 내부 유틸리티 */
final class TextureNames {
    private TextureNames() {}

    static String strip(String path, String folder) {
        String clean = path.replace('\\', '/');
        if (clean.startsWith(folder)) clean = clean.substring(folder.length());
        int dot = clean.lastIndexOf('.');
        return dot > clean.lastIndexOf('/') ? clean.substring(0, dot) : clean;
    }
}
