package io.github.lumpq.snowlib.core.platform;

public final class PlatformLoader {
    private static final String BASE = "io.github.lumpq.snowlib.platform.";

    private static PlatformAdapter fixed;

    private PlatformLoader() {}

    /** 시험용: 서버를 살펴보지 않고 쓸 구현 */
    public static void use(PlatformAdapter adapter) { fixed = adapter; }

    public static PlatformAdapter load() {
        if (fixed != null) return fixed;
        String className;
        if (exists("io.papermc.paper.threadedregions.RegionizedServer")) {
            className = BASE + "folia.FoliaAdapter"; // Folia 서버 구현 클래스는 Folia에만 있음
        } else if (exists("io.papermc.paper.threadedregions.scheduler.AsyncScheduler")) {
            className = BASE + "paper.PaperAdapter";
        } else {
            className = BASE + "spigot.SpigotAdapter";
        }
        try {
            return (PlatformAdapter) Class.forName(className).getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("플랫폼 어댑터 로드 실패: " + className, e);
        }
    }

    private static boolean exists(String className) {
        try {
            Class.forName(className);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
}
