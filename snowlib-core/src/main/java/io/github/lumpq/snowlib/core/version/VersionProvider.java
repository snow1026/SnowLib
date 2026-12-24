package io.github.lumpq.snowlib.core.version;

/** 각 버전 모듈의 진입점. 클래스 이름은 nms-versions 파일에 적혀 있어 필요할 때만 로드됨 */
public interface VersionProvider {
    VersionBridge create(VersionContext context);
}
