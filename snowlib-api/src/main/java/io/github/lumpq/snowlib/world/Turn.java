package io.github.lumpq.snowlib.world;

import org.bukkit.block.BlockFace;
import org.bukkit.block.structure.Mirror;
import org.bukkit.block.structure.StructureRotation;

/**
 * 구조물을 돌리고 뒤집는 방법입니다. 뒤집은 다음 돌립니다.
 *
 * @param quarters 위에서 보아 시계 방향으로 90도씩 돌리는 횟수, 0부터 3까지
 * @param mirrored 동서를 뒤집을지 여부
 */
@SuppressWarnings("unused")
public record Turn(int quarters, boolean mirrored) {
    /** 그대로 놓습니다. */
    public static final Turn NONE = new Turn(0, false);

    private static final BlockFace[] SIDES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};

    /** 횟수를 0부터 3까지로 맞춥니다. */
    public Turn { quarters = Math.floorMod(quarters, 4); }

    /**
     * 각도로 만듭니다.
     *
     * @param angle 시계 방향 각도; 90의 배수
     * @return 방향
     * @throws IllegalArgumentException 90의 배수가 아닌 경우
     */
    public static Turn degrees(int angle) {
        if (angle % 90 != 0) throw new IllegalArgumentException("각도는 90의 배수여야 합니다: " + angle);
        return new Turn(angle / 90, false);
    }

    /**
     * 구조물 안의 자리가 어디로 옮겨 가는지 구합니다. 결과도 가장 작은 모서리를 0으로 봅니다.
     *
     * @param x 원래 x
     * @param z 원래 z
     * @param width 원래 x축 크기
     * @param length 원래 z축 크기
     * @return 새 x와 z
     */
    public int[] apply(int x, int z, int width, int length) {
        int from = mirrored ? width - 1 - x : x;
        return switch (quarters) {
            case 1 -> new int[] {length - 1 - z, from};
            case 2 -> new int[] {width - 1 - from, length - 1 - z};
            case 3 -> new int[] {z, width - 1 - from};
            default -> new int[] {from, z};
        };
    }

    /**
     * 방향이 어디를 보게 되는지 구합니다.
     *
     * @param face 원래 방향
     * @return 새 방향; 위와 아래, 대각선은 그대로
     */
    public BlockFace apply(BlockFace face) {
        for (int i = 0; i < 4; i++) {
            if (SIDES[i] != face) continue;
            int side = mirrored && i % 2 == 1 ? 4 - i : i;
            return SIDES[(side + quarters) % 4];
        }
        return face;
    }

    /**
     * 이 방향을 보던 것이 원하는 방향을 보게 하는 회전을 찾습니다.
     *
     * @param from 원래 방향
     * @param to 원하는 방향
     * @return 회전
     */
    public static Turn between(BlockFace from, BlockFace to) {
        for (int i = 0; i < 4; i++) if (new Turn(i, false).apply(from) == to) return new Turn(i, false);
        return NONE;
    }

    /** {@return Bukkit의 회전} */
    public StructureRotation rotation() { return new StructureRotation[] {StructureRotation.NONE, StructureRotation.CLOCKWISE_90, StructureRotation.CLOCKWISE_180, StructureRotation.COUNTERCLOCKWISE_90}[quarters]; }

    /** {@return Bukkit의 뒤집기} */
    public Mirror mirror() { return mirrored ? Mirror.FRONT_BACK : Mirror.NONE; }
}
