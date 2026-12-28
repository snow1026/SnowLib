package io.github.lumpq.snowlib.test;

import io.github.lumpq.snowlib.core.platform.FormBridge;
import io.github.lumpq.snowlib.core.platform.MobWalker;
import io.github.lumpq.snowlib.platform.paper.PaperAdapter;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;
import org.mockbukkit.mockbukkit.entity.LivingEntityMock;
import org.mockbukkit.mockbukkit.simulate.entity.LivingEntitySimulation;

/** 글과 명령어는 Paper와 같고, 시간과 움직임은 시험이 정함 */
final class TestPlatform extends PaperAdapter {
    final TestScheduler.Clock clock = new TestScheduler.Clock();
    final TestWalker walker = new TestWalker();

    @Override public SnowScheduler createScheduler(Plugin owner) { return new TestScheduler(owner, clock); }

    @Override public MobWalker walker() { return walker; }

    /** MockBukkit의 damage는 이벤트 없이 체력만 줄임 */
    @Override
    public void strike(LivingEntity target, double amount, Entity source) {
        if (target.isDead() || target.isInvulnerable()) return;
        if (source != null) new LivingEntitySimulation((LivingEntityMock) target).simulateDamage(amount, source);
        else new LivingEntitySimulation((LivingEntityMock) target).simulateDamage(amount, DamageSource.builder(DamageType.GENERIC).build());
    }

    @Override public void freeze(Mob mob) { mob.setAware(false); }

    @Override public void pickup(LivingEntity entity, boolean value) {}

    /** 가짜 서버의 몹은 멀어져도 사라지지 않음 */
    @Override public void keep(LivingEntity entity) {}

    @Override
    public EquipmentSlot slot(Material type) {
        String name = type.name();
        if (name.endsWith("_HELMET") || name.endsWith("_HEAD") || name.endsWith("_SKULL") || name.equals("CARVED_PUMPKIN")) return EquipmentSlot.HEAD;
        if (name.endsWith("_CHESTPLATE") || name.equals("ELYTRA")) return EquipmentSlot.CHEST;
        if (name.endsWith("_LEGGINGS")) return EquipmentSlot.LEGS;
        if (name.endsWith("_BOOTS")) return EquipmentSlot.FEET;
        return name.equals("SHIELD") ? EquipmentSlot.OFF_HAND : EquipmentSlot.HAND;
    }

    @Override
    public void attack(LivingEntity attacker, Entity target) {
        AttributeInstance damage = attacker.getAttribute(Attribute.ATTACK_DAMAGE);
        if (target instanceof LivingEntity living) strike(living, damage == null ? 1 : damage.getValue(), attacker);
    }

    /** Dialog 화면은 흉내 낼 수 없어 GUI와 채팅을 씀 */
    @Override public FormBridge forms() { return null; }
}
