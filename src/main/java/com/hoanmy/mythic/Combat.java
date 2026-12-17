package com.hoanmy.mythic;

import net.minecraft.core.particles.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3f;
import java.util.*;
import java.util.function.IntConsumer;

@Mod.EventBusSubscriber(modid = Main.ID)
public class Combat {
    private static final Map<String, Long> READY = new HashMap<>();
    private static final Map<String, Long> BUFFS = new HashMap<>();
    private static final Map<UUID, Integer> SOULS = new HashMap<>();
    private static final Map<UUID, Long> NOHEAL = new HashMap<>();
    private static final Map<UUID, Deque<double[]>> HISTORY = new HashMap<>();
    private static final List<Task> TASKS = new ArrayList<>();
    private static boolean extra;

    private static class Task {
        int age; final int delay, life; final IntConsumer run;
        Task(int delay, int life, IntConsumer run) { this.delay = delay; this.life = life; this.run = run; }
    }
    private static void later(int delay, int life, IntConsumer run) { TASKS.add(new Task(delay, life, run)); }

    private static long now(Entity e) { return e.getServer().overworld().getGameTime(); }
    private static void buff(Player p, String k, int sec) { BUFFS.put(p.getUUID() + k, now(p) + sec * 20L); }
    private static boolean has(Player p, String k) { return BUFFS.getOrDefault(p.getUUID() + k, 0L) > now(p); }
    private static void effect(LivingEntity e, MobEffect m, int sec, int amp) { e.addEffect(new MobEffectInstance(m, sec * 20, amp)); }

    private static void fx(ServerLevel l, Skills.Weapon w, Vec3 at, int n, double spread) {
        l.sendParticles(new DustParticleOptions(new Vector3f(w.r(), w.g(), w.b()), 1.6f), at.x, at.y, at.z, n, spread, spread, spread, 0);
        l.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, Math.max(1, n / 8), spread, spread, spread, 0.02);
    }

    private static void ring(ServerLevel l, Skills.Weapon w, Vec3 c, double r) {
        for (int i = 0; i < 48; i++) {
            double a = Math.PI * 2 * i / 48;
            fx(l, w, c.add(Math.cos(a) * r, 0.2, Math.sin(a) * r), 2, 0.05);
        }
    }

    private static List<LivingEntity> near(ServerPlayer p, ServerLevel l, Vec3 c, double r) {
        return l.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(r),
                e -> e != p && e.isAlive() && !e.isAlliedTo(p) && !(e instanceof Player o && !p.canHarmPlayer(o))
                        && !(e instanceof TamableAnimal t && t.isOwnedBy(p))
                        && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand)
                        && e.position().distanceTo(c) <= r + 1);
    }

    private static void hit(ServerPlayer p, ServerLevel l, LivingEntity e, float dmg, String f) {
        if (!e.isAlive()) return;
        e.invulnerableTime = 0;
        extra = true;
        e.hurt(l.damageSources().playerAttack(p), dmg);
        extra = false;
        if (f.contains("fire")) e.setSecondsOnFire(5);
        if (f.contains("slow")) effect(e, MobEffects.MOVEMENT_SLOWDOWN, 4, 2);
        if (f.contains("weak")) effect(e, MobEffects.WEAKNESS, 6, 1);
        if (f.contains("glow")) effect(e, MobEffects.GLOWING, 10, 0);
        if (f.contains("noheal")) NOHEAL.put(e.getUUID(), now(p) + 160);
        if (f.contains("drain")) p.heal(dmg * 0.25f);
        if (f.contains("zap")) bolt(p, l, e.position(), true);
        if (f.contains("knock")) { e.setDeltaMovement(e.getDeltaMovement().add(0, 0.8, 0)); e.hurtMarked = true; }
        if (f.contains("pull")) {
            Vec3 d = p.position().subtract(e.position()).normalize().scale(0.8);
            e.setDeltaMovement(d.x, 0.3, d.z); e.hurtMarked = true;
        }
    }

    private static void bolt(ServerPlayer p, ServerLevel l, Vec3 at, boolean visual) {
        LightningBolt b = EntityType.LIGHTNING_BOLT.create(l);
        if (b == null) return;
        b.moveTo(at); b.setCause(p); b.setVisualOnly(visual);
        l.addFreshEntity(b);
    }

    private static void area(ServerPlayer p, ServerLevel l, Skills.Weapon w, Vec3 c, double r, float dmg, String f) {
        ring(l, w, c, r); ring(l, w, c, r / 2);
        near(p, l, c, r).forEach(e -> hit(p, l, e, dmg, f));
    }

    private static Vec3 aim(ServerPlayer p, double range) {
        return p.pick(range, 0, false).getLocation();
    }

    /** Sóng chém bay về phía trước, mỗi tick tiến 2 ô. */
    private static void wave(ServerPlayer p, ServerLevel l, Skills.Weapon w, Skills.Skill s, double yaw) {
        Vec3 start = p.getEyePosition().add(0, -0.3, 0);
        Vec3 dir = p.getLookAngle().yRot((float) yaw);
        Vec3 side = dir.cross(new Vec3(0, 1, 0)).normalize();
        double width = s.flags().contains("big") ? 3 : 1.5;
        int out = (int) Math.ceil(s.range() / 2);
        boolean back = s.flags().contains("back");
        Set<UUID> done = new HashSet<>();
        later(0, back ? out * 2 : out, t -> {
            if (back && t == out) done.clear();
            Vec3 c = start.add(dir.scale(2.0 * (t < out ? t + 1 : out * 2 - t)));
            for (double i = -width; i <= width; i += 0.3)
                fx(l, w, c.add(side.scale(i)).add(dir.scale(-i * i * 0.2)), 2, 0.05);
            for (LivingEntity e : near(p, l, c, width))
                if (done.add(e.getUUID())) hit(p, l, e, s.dmg(), s.flags());
        });
    }

    public static void cast(ServerPlayer p, int slot) {
        if (slot < 0 || slot > 4 || p.isSpectator() || !p.isAlive()) return;
        var key = ForgeRegistries.ITEMS.getKey(p.getMainHandItem().getItem());
        if (key == null || !key.getNamespace().equals(Main.ID)) return;
        Skills.Weapon w = Skills.ALL.get(key.getPath());
        if (w == null) return;
        String cd = p.getUUID() + key.getPath() + slot;
        if (READY.getOrDefault(cd, 0L) > now(p)) return;
        Skills.Skill s = w.skills().get(slot);
        int ticks = p.isCreative() ? 20 : Skills.COOLDOWN[slot] * 20;
        READY.put(cd, now(p) + ticks);
        Main.NET.send(PacketDistributor.PLAYER.with(() -> p), new Main.Cooldown(key.getPath(), slot, ticks));

        ServerLevel l = p.serverLevel();
        String f = s.flags();
        p.displayClientMessage(Component.literal("✦ " + s.name() + " ✦"), true);
        l.playSound(null, p.blockPosition(), slot == 4 ? SoundEvents.TRIDENT_THUNDER : SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 1f, slot == 4 ? 1f : 0.8f);
        fx(l, w, p.position().add(0, 1, 0), 30, 0.6);

        switch (s.type()) {
            case "WAVE" -> {
                wave(p, l, w, s, 0);
                if (f.contains("triple")) { wave(p, l, w, s, 0.35); wave(p, l, w, s, -0.35); }
            }
            case "NOVA" -> {
                if (f.contains("freeze")) {
                    for (LivingEntity e : near(p, l, p.position(), s.range())) {
                        if (e instanceof Mob m && !m.isNoAi() && m.canChangeDimensions()) {
                            m.setNoAi(true);
                            m.getPersistentData().putLong("hoanmy_frozen", now(p) + 100);
                        } else effect(e, MobEffects.MOVEMENT_SLOWDOWN, 5, 6);
                    }
                    ring(l, w, p.position(), s.range());
                } else area(p, l, w, p.position(), s.range(), s.dmg(), f);
            }
            case "ZONE" -> {
                String[] a = f.split(" ");
                int life = Integer.parseInt(a[1]);
                Vec3 fixed = aim(p, 16);
                boolean follow = a[0].equals("seek") || a[0].equals("orbit") || a[0].equals("zap") || a[0].equals("drain");
                later(0, life, t -> {
                    Vec3 c = follow ? p.position() : fixed;
                    if (t % 5 == 0) ring(l, w, c, a[0].equals("orbit") ? 2.5 : s.range());
                    if (t % 20 != 0) return;
                    List<LivingEntity> targets = near(p, l, c, s.range());
                    if (a[0].equals("seek")) targets = targets.stream().limit(3).toList();
                    for (LivingEntity e : targets) {
                        fx(l, w, e.position().add(0, 1, 0), 20, 0.4);
                        hit(p, l, e, s.dmg(), a[0].equals("drain") ? "drain" : a[0].equals("zap") ? "zap" : "");
                        if (a[0].equals("pull")) {
                            Vec3 d = c.subtract(e.position()).normalize().scale(0.7);
                            e.setDeltaMovement(d); e.hurtMarked = true;
                        }
                    }
                });
                if (f.contains("finale")) later(life, 1, t -> {
                    l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, fixed.x, fixed.y, fixed.z, 1, 0, 0, 0, 0);
                    area(p, l, w, fixed, s.range() + 2, s.dmg() * 4, "knock");
                });
            }
            case "DELAY" -> {
                Vec3 c = aim(p, 24);
                later(0, 20, t -> fx(l, w, c.add(0, 10 - t / 2.0, 0), 25, 0.3));
                later(20, 1, t -> {
                    l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 1, 0, 0, 0, 0);
                    area(p, l, w, c, s.range(), s.dmg(), f);
                });
            }
            case "STRIKE" -> {
                Vec3 c = aim(p, s.range());
                bolt(p, l, c, true);
                area(p, l, w, c, 3, s.dmg(), "");
            }
            case "DASH" -> {
                Vec3 d = p.getLookAngle().scale(s.range() / 4);
                p.setDeltaMovement(d.x, Math.max(0.2, d.y * 0.5), d.z); p.hurtMarked = true;
                Set<UUID> done = new HashSet<>();
                later(0, 10, t -> {
                    fx(l, w, p.position().add(0, 1, 0), 15, 0.3);
                    for (LivingEntity e : near(p, l, p.position(), 2))
                        if (done.add(e.getUUID())) hit(p, l, e, s.dmg(), f);
                });
            }
            case "LEAP" -> {
                Vec3 d = p.getLookAngle();
                p.setDeltaMovement(d.x * 0.8, 1.2, d.z * 0.8); p.hurtMarked = true;
                buff(p, "nofall", 6);
                boolean[] landed = {false};
                later(8, 100, t -> {
                    if (!landed[0] && p.onGround()) {
                        landed[0] = true;
                        area(p, l, w, p.position(), s.range(), s.dmg(), "knock");
                    }
                });
            }
            case "BLINK" -> {
                Vec3 to = aim(p, s.range()).subtract(p.getLookAngle());
                fx(l, w, p.position().add(0, 1, 0), 60, 0.8);
                p.teleportTo(to.x, to.y, to.z);
                fx(l, w, to.add(0, 1, 0), 60, 0.8);
            }
            case "BACKSTAB" -> near(p, l, p.position(), s.range()).stream()
                    .min(Comparator.comparingDouble(p::distanceToSqr)).ifPresent(e -> {
                        Vec3 look = e.getLookAngle();
                        Vec3 to = e.position().subtract(new Vec3(look.x, 0, look.z).normalize().scale(1.5));
                        if (l.noCollision(p, p.getBoundingBox().move(to.subtract(p.position())))) p.teleportTo(to.x, to.y, to.z);
                        hit(p, l, e, s.dmg(), "");
                        fx(l, w, e.position().add(0, 1, 0), 50, 0.6);
                    });
            case "MULTI" -> later(0, 25, t -> {
                if (t % 5 != 0) return;
                Vec3 c = p.position().add(p.getLookAngle().scale(2.5)).add(0, 1, 0);
                l.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 2, 0.5, 0.3, 0.5, 0);
                fx(l, w, c, 25, 0.8);
                near(p, l, c, 3).forEach(e -> hit(p, l, e, s.dmg(), ""));
            });
            case "HEAL" -> {
                p.heal(p.getMaxHealth() * 0.4f);
                if (f.contains("repair")) p.getMainHandItem().setDamageValue(0);
            }
            case "GUARD" -> {
                buff(p, f.contains("reflect") ? "reflect" : "guard", 3);
                if (f.contains("heal")) p.heal(8);
                if (!f.contains("reflect") && !f.contains("heal")) effect(p, MobEffects.ABSORPTION, 10, 4);
                later(0, 60, t -> { if (t % 4 == 0) ring(l, w, p.position().add(0, 1, 0), 1.3); });
            }
            case "REWIND" -> {
                Deque<double[]> h = HISTORY.get(p.getUUID());
                if (h != null && !h.isEmpty()) {
                    double[] o = h.peekFirst();
                    if (o[4] == l.dimension().location().hashCode()) {
                        p.teleportTo(o[0], o[1], o[2]);
                        p.setHealth(Math.max(p.getHealth(), (float) o[3]));
                    }
                }
            }
            case "FEAST" -> {
                int souls = SOULS.getOrDefault(p.getUUID(), 0);
                SOULS.put(p.getUUID(), 0);
                area(p, l, w, p.position(), s.range(), s.dmg() + souls * 4, "knock");
            }
            case "BUFF" -> {
                if (f.contains("str")) {
                    for (Player o : l.players()) if (o.distanceTo(p) <= s.range()) effect(o, MobEffects.DAMAGE_BOOST, 15, 1);
                } else if (f.equals("phase")) {
                    effect(p, MobEffects.INVISIBILITY, 4, 0);
                    effect(p, MobEffects.MOVEMENT_SPEED, 4, 3);
                    buff(p, "guard", 4);
                } else if (f.equals("haste")) {
                    effect(p, MobEffects.MOVEMENT_SPEED, 10, 2);
                    effect(p, MobEffects.DIG_SPEED, 10, 3);
                } else if (f.equals("pride")) {
                    effect(p, MobEffects.DAMAGE_RESISTANCE, 12, 1);
                    buff(p, "pride", 12);
                } else if (f.equals("dragonblood")) {
                    effect(p, MobEffects.FIRE_RESISTANCE, 30, 0);
                    effect(p, MobEffects.HEALTH_BOOST, 30, 4);
                    p.heal(20);
                } else {
                    if (f.equals("sacrifice")) p.setHealth(Math.max(1, p.getHealth() * 0.7f));
                    if (f.equals("berserk")) effect(p, MobEffects.DIG_SPEED, 10, 2);
                    buff(p, f, f.equals("vamp") ? 6 : 10);
                }
            }
            default -> {}
        }
    }

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent e) {
        if (!(e.getSource().getEntity() instanceof ServerPlayer p)) return;
        float m = 1;
        if (has(p, "sacrifice")) m *= 3;
        if (has(p, "berserk")) m *= 1.5f;
        if (has(p, "bossbane") && e.getEntity().getMaxHealth() >= 100) m *= 2;
        if (has(p, "sunrise")) m *= p.level().isDay() ? 1.8f : 1.2f;
        e.setAmount(e.getAmount() * m);
        if (has(p, "vamp")) p.heal(e.getAmount() * 0.3f);
        if (has(p, "echo") && !extra) {
            LivingEntity t = e.getEntity();
            float d = e.getAmount() * 0.5f;
            later(20, 1, x -> hit(p, p.serverLevel(), t, d, ""));
        }
    }

    @SubscribeEvent
    public static void onAttacked(LivingAttackEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if (has(p, "guard")) e.setCanceled(true);
        else if (has(p, "reflect")) {
            e.setCanceled(true);
            if (!extra && e.getSource().getEntity() instanceof LivingEntity a && a != p)
                hit(p, p.serverLevel(), a, e.getAmount(), "");
        }
    }

    @SubscribeEvent
    public static void onKnock(LivingKnockBackEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && has(p, "pride")) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && has(p, "nofall")) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHeal(LivingHealEvent e) {
        LivingEntity t = e.getEntity();
        if (!t.level().isClientSide && NOHEAL.getOrDefault(t.getUUID(), 0L) > now(t)) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        if (e.getSource().getEntity() instanceof ServerPlayer p && has(p, "soulmark"))
            SOULS.merge(p.getUUID(), 1, (a, b) -> Math.min(10, a + b));
    }

    /** Gỡ đóng băng, kể cả khi server đã khởi động lại. */
    @SubscribeEvent
    public static void onLiving(LivingEvent.LivingTickEvent e) {
        if (!(e.getEntity() instanceof Mob m) || m.level().isClientSide) return;
        long until = m.getPersistentData().getLong("hoanmy_frozen");
        if (until > 0 && now(m) >= until) {
            m.setNoAi(false);
            m.getPersistentData().remove("hoanmy_frozen");
        }
    }

    @SubscribeEvent
    public static void onPlayer(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || p.tickCount % 4 != 0) return;
        Deque<double[]> h = HISTORY.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
        h.addLast(new double[]{p.getX(), p.getY(), p.getZ(), p.getHealth(), p.level().dimension().location().hashCode()});
        if (h.size() > 20) h.removeFirst();
    }

    @SubscribeEvent
    public static void onServer(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        for (Task t : new ArrayList<>(TASKS)) {
            int step = t.age++ - t.delay;
            if (step >= 0) t.run.accept(step);
            if (step >= t.life - 1) TASKS.remove(t);
        }
    }

    @SubscribeEvent
    public static void onStop(net.minecraftforge.event.server.ServerStoppedEvent e) {
        TASKS.clear(); READY.clear(); BUFFS.clear(); HISTORY.clear(); SOULS.clear(); NOHEAL.clear();
    }
}
