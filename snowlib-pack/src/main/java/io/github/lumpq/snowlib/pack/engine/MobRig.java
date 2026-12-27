package io.github.lumpq.snowlib.pack.engine;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 몹 모델의 뼈대. 움직임이 없는 모델은 뼈대가 하나뿐임. 부모는 항상 자식보다 앞에 있음 */
public record MobRig(List<Bone> bones, Map<String, MobAnimation> animations, List<Hitbox> hitboxes) {
    private static final float PIXEL = 1 / 16f;

    /**
     * @param parent 부모의 번호; 없으면 -1
     * @param pivot 회전 중심(픽셀). x와 z는 8, y는 0이 몹의 발 위치
     * @param rotation 기본 회전(도)
     * @param item 이 부분의 모델; 자식을 묶기만 하는 뼈대는 null
     * @param scale 좌표 제한 때문에 줄인 모델을 되돌릴 배율
     */
    public record Bone(String name, int parent, double[] pivot, double[] rotation, AssetId item, double scale) {}

    /**
     * 뼈대를 따라다니는 맞는 부분. 표시되지 않음.
     *
     * @param bone 붙어 있는 뼈대의 번호
     * @param center 뼈대의 회전 중심에서 상자 한가운데까지(픽셀)
     * @param size 상자의 크기(픽셀)
     * @param multiplier 이곳을 맞았을 때의 피해 배율
     */
    public record Hitbox(String name, int bone, double[] center, double[] size, double multiplier) {
        public float width() { return (float) Math.max(size[0], size[2]) * PIXEL; }

        public float height() { return (float) size[1] * PIXEL; }

        /** @return 몹의 발에서 상자 한가운데까지. Item Display처럼 yaw 0을 기준으로 하므로 몹의 방향만큼 돌려 써야 함 */
        public Vector3f offset(List<Pose> poses) {
            Pose pose = poses.get(bone);
            return new Vector3f((float) -center[0], (float) center[1], (float) -center[2]).mul(PIXEL).mul(pose.scale())
                    .rotate(pose.rotation()).add(pose.translation());
        }
    }

    /** Item Display에 넣을 값. 위치는 발을 기준으로 한 블록 단위 */
    public record Pose(Vector3f translation, Quaternionf rotation, Vector3f scale) {}

    static MobRig still(AssetId item, double scale) {
        return new MobRig(List.of(new Bone("root", -1, new double[] {8, 8, 8}, new double[3], item, scale)), Map.of(), List.of());
    }

    /** @param animation 재생할 움직임; 기본 자세는 null */
    public List<Pose> pose(MobAnimation animation, double seconds) {
        double time = animation == null ? 0 : animation.clip(seconds);
        List<Pose> world = new ArrayList<>(bones.size());
        List<Pose> result = new ArrayList<>(bones.size());
        for (int i = 0; i < bones.size(); i++) {
            Bone bone = bones.get(i);
            MobAnimation.Track track = animation == null ? null : animation.tracks().get(i);
            double[] turn = track == null ? new double[3] : MobAnimation.sample(track.rotation(), time, 0);
            double[] move = track == null ? new double[3] : MobAnimation.sample(track.position(), time, 0);
            double[] size = track == null ? new double[] {1, 1, 1} : MobAnimation.sample(track.scale(), time, 1);
            double[] origin = bone.parent() < 0 ? new double[] {8, 0, 8} : bones.get(bone.parent()).pivot();

            Vector3f offset = new Vector3f((float) (bone.pivot()[0] - origin[0] + move[0]), (float) (bone.pivot()[1] - origin[1] + move[1]),
                    (float) (bone.pivot()[2] - origin[2] + move[2])).mul(PIXEL);
            Quaternionf rotation = new Quaternionf().rotationZYX(radians(bone.rotation()[2] + turn[2]),
                    radians(bone.rotation()[1] + turn[1]), radians(bone.rotation()[0] + turn[0]));
            Vector3f scale = new Vector3f((float) size[0], (float) size[1], (float) size[2]);
            if (bone.parent() >= 0) {
                Pose parent = world.get(bone.parent());
                offset.mul(parent.scale()).rotate(parent.rotation()).add(parent.translation());
                rotation = new Quaternionf(parent.rotation()).mul(rotation);
                scale.mul(parent.scale());
            }
            world.add(new Pose(offset, rotation, scale));
            // Item Display는 모델을 y축으로 180도 돌려 그리므로 위치와 회전도 같은 기준으로 바꿈
            result.add(new Pose(new Vector3f(-offset.x, offset.y, -offset.z), new Quaternionf(-rotation.x, rotation.y, -rotation.z, rotation.w),
                    new Vector3f(scale).mul((float) bone.scale())));
        }
        return result;
    }

    private static float radians(double degrees) { return (float) Math.toRadians(degrees); }
}
