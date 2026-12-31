package mm;

import static mm.MultiMode.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** 50 original swords and bows plus 12 wands, each with a mana ability. SkyBlock only. */
public class Weapons implements Listener {
    private static final String[] NAMES = {
            "Twig Edge", "Cinder Knife", "Gale Saber", "Frost Needle", "Sapling Fang", "Ember Cleaver", "Leechblade", "Skyhook", "Glint Lance", "Gravity Bow",
            "Quickstep Blade", "Boulder Maul", "Spark Rapier", "Dew Sword", "Rime Edge", "Ashbrand", "Bloodthorn", "Updraft Sabre", "Prism Blade", "Tangle Bow",
            "Rift Katana", "Quake Breaker", "Tempest Fang", "Verdant Oath", "Winter Vow", "Pyre Falchion", "Night Sipper", "Cloudsplitter", "Sunray Sword", "Maelstrom Bow",
            "Mirage Scimitar", "Comet Hammer", "Thunder Pike", "Lifewood Blade", "Glacier Reaver", "Inferno Glaive", "Soul Reaver", "Titan Launcher", "Aurora Edge", "Singularity Bow",
            "Voidstep Blade", "Supernova", "Stormheart", "Eternal Bloom", "Absolute Zero", "Dragonfire", "Crimson Crown", "Heaven's Lift", "Starpiercer", "Event Horizon"};
    private static final String[] WANDS = {"Blink Rod", "Burst Wand", "Storm Staff", "Mending Wand", "Frost Scepter", "Flame Rod",
            "Siphon Staff", "Lifting Wand", "Beam Scepter", "Vortex Staff", "Archmage Burst", "Archmage Storm"};
    private static final String[] ABILITY = {"Blink", "Nova", "Storm Call", "Mend", "Frost Ring", "Flame Wave", "Leech", "Uppercut", "Beam", "Vortex",
            "Shadow Strike", "Void Burst", "Meteor Rain", "Soul Harvest", "Blade Dance", "Ice Prison", "Inferno Ring", "War Cry", "Chain Lightning", "Dragon Breath"};
    private static final String[] RARITY = {"&f", "&a", "&9", "&5", "&6"};

    private final MultiMode mm;
    private final NamespacedKey tag;
    private final Map<UUID, Double> mana = new HashMap<>();
    private final Map<UUID, Long> used = new HashMap<>();
    private boolean casting;

    Weapons(MultiMode mm) {
        this.mm = mm;
        tag = MultiMode.key("sbweapon");
        Bukkit.getScheduler().runTaskTimer(mm, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) if (mm.sb.in(p)) mana.put(p.getUniqueId(), (double) Math.min(maxMana(p), mana(p) + 5));
        }, 20, 20);
    }

    int maxMana(Player p) { return 100 + 2 * mm.sb.shop.level(p, "combat"); }
    int mana(Player p) { return (int) (double) mana.getOrDefault(p.getUniqueId(), 100.0); }

    // ids: 0-49 weapons, 50-61 wands
    private static boolean wand(int id) { return id >= 50; }
    private static boolean bow(int id) { return id < 50 && id % 10 == 9; }
    private static int ability(int id) { // legendary weapons (41-50) have their own abilities
        return wand(id) ? (id == 60 ? 11 : id == 61 ? 18 : (id - 50) % 10) : id >= 40 ? id - 30 : id % 10; }
    private static int tier(int id) { return wand(id) ? Math.min(4, (id - 50) / 3 + 1) : id / 10; }
    private static int power(int id) { return wand(id) ? 12 + (id - 50) * 9 : 6 + id * 2; }
    private static int cost(int id) { return 30 + tier(id) * 8; }
    private static long price(int id) { return wand(id) ? 2500L * (id - 49) : 150L * (id + 1) * (1 + id / 10); }

    private ItemStack weapon(int id) {
        int t = tier(id);
        Material type = wand(id) ? (id % 2 == 0 ? Material.BLAZE_ROD : Material.STICK) : bow(id) ? Material.BOW
                : new Material[]{Material.IRON_SWORD, Material.GOLDEN_SWORD, Material.DIAMOND_SWORD, Material.DIAMOND_SWORD, Material.NETHERITE_SWORD}[t];
        String how = bow(id) ? "Left click" : "Right click";
        ItemStack i = item(type, RARITY[t] + "&l" + (wand(id) ? WANDS[id - 50] : NAMES[id]),
                "&7Damage: &c+" + (wand(id) ? power(id) / 3 : power(id)), "", "&6Ability: " + ABILITY[ability(id)] + " &e&l" + how.toUpperCase(),
                "&7Mana cost: &3" + cost(id), "", RARITY[t] + "&l" + new String[]{"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY"}[t] + (wand(id) ? " WAND" : bow(id) ? " BOW" : " SWORD"));
        ItemMeta m = i.getItemMeta();
        m.setUnbreakable(true);
        m.getPersistentDataContainer().set(tag, PersistentDataType.INTEGER, id);
        m.addEnchant(org.bukkit.enchantments.Enchantment.getByKey(NamespacedKey.minecraft("unbreaking")), 1, true);
        i.setItemMeta(m);
        return i;
    }

    private int id(ItemStack i) {
        if (i == null || !i.hasItemMeta()) return -1;
        Integer n = i.getItemMeta().getPersistentDataContainer().get(tag, PersistentDataType.INTEGER);
        return n == null || n < 0 || n >= 62 ? -1 : n;
    }

    /** Base damage for a SkyBlock hit: the weapon's own, unless this is an ability. */
    double damage(Player p, Entity damager, double vanilla) {
        if (casting) return vanilla;
        if (damager instanceof Projectile pr) {
            Integer n = pr.getPersistentDataContainer().get(tag, PersistentDataType.INTEGER);
            return n == null ? vanilla : power(n) * Math.min(1, vanilla / 9);
        }
        int id = id(p.getInventory().getItemInMainHand());
        return id < 0 ? vanilla : wand(id) ? power(id) / 3.0 : power(id);
    }

    void shop(Player p, int page) {
        if (!mm.sb.in(p)) { msg(p, "&cGo to SkyBlock first (/sb)."); return; }
        Menu m = new Menu(page == 2 ? "Wands" : "Weapons " + (page + 1) + "/2", 6).theme(Material.RED_STAINED_GLASS_PANE);
        int from = page == 2 ? 50 : page * 25, to = page == 2 ? 62 : from + 25;
        for (int id = from; id < to; id++) {
            int n = id - from, chosen = id;
            ItemStack icon = weapon(id);
            ItemMeta meta = icon.getItemMeta();
            List<String> lore = new ArrayList<>(meta.getLore());
            lore.add(color("&eCost: " + price(id) + " coins"));
            meta.setLore(lore);
            icon.setItemMeta(meta);
            m.set(10 + n / 7 * 9 + n % 7, icon, e -> { if (mm.sb.shop.pay(p, price(chosen))) give(p, weapon(chosen)); });
        }
        m.set(48, item(Material.IRON_SWORD, "&eWeapons page 1"), e -> shop(p, 0));
        m.set(49, item(Material.DIAMOND_SWORD, "&eWeapons page 2"), e -> shop(p, 1));
        m.set(50, item(Material.BLAZE_ROD, "&eWands"), e -> shop(p, 2));
        m.open(p);
    }

    @EventHandler public void use(PlayerInteractEvent e) {
        int id = id(e.getItem());
        if (id < 0 || e.getHand() != EquipmentSlot.HAND) return;
        Action a = e.getAction();
        boolean right = a == Action.RIGHT_CLICK_AIR || a == Action.RIGHT_CLICK_BLOCK, left = a == Action.LEFT_CLICK_AIR || a == Action.LEFT_CLICK_BLOCK;
        if (bow(id) ? !left : !right) return;
        Player p = e.getPlayer();
        if (!mm.sb.in(p)) return;
        if (System.currentTimeMillis() - used.getOrDefault(p.getUniqueId(), 0L) < 700) return;
        if (mana(p) < cost(id)) { msg(p, "&cNot enough mana (" + mana(p) + "/" + cost(id) + ")."); return; }
        used.put(p.getUniqueId(), System.currentTimeMillis());
        mana.put(p.getUniqueId(), (double) mana(p) - cost(id));
        casting = true;
        try { cast(p, ability(id), power(id) * (wand(id) ? 1.5 : 0.8)); } finally { casting = false; }
    }

    private void potion(LivingEntity e, String key, int seconds, int level) {
        PotionEffectType t = PotionEffectType.getByKey(NamespacedKey.minecraft(key));
        if (t != null) e.addPotionEffect(new PotionEffect(t, seconds * 20, level));
    }

    private List<LivingEntity> near(Player p, Location at, double r) {
        return at.getWorld().getNearbyEntities(at, r, r, r).stream()
                .filter(x -> (x instanceof Monster || x instanceof Slime || x instanceof Ghast) && mm.botType(x) == null)
                .map(x -> (LivingEntity) x).toList();
    }

    private void burst(Location at, Particle particle, int count, double spread) {
        at.getWorld().spawnParticle(particle, at, count, spread, spread / 2, spread, 0.05);
    }

    private void cast(Player p, int ability, double power) {
        Location me = p.getLocation().add(0, 1, 0);
        Vector look = p.getLocation().getDirection();
        String sound = "entity.evoker.cast_spell";
        switch (ability) {
            case 0 -> { // Blink: stop before walls
                Location to = p.getLocation();
                for (int i = 0; i < 8; i++) {
                    Location next = to.clone().add(look);
                    if (next.getBlock().getType().isSolid() || next.clone().add(0, 1, 0).getBlock().getType().isSolid()) break;
                    to = next;
                }
                burst(me, Particle.PORTAL, 40, 0.5);
                p.setFallDistance(0);
                p.teleport(to);
                sound = "entity.enderman.teleport";
            }
            case 1 -> { // Nova
                burst(me, Particle.EXPLOSION, 8, 3);
                near(p, me, 6).forEach(m -> m.damage(power, p));
                sound = "entity.generic.explode";
            }
            case 2 -> near(p, me, 10).stream().limit(4).forEach(m -> {
                m.getWorld().strikeLightningEffect(m.getLocation());
                m.damage(power, p);
            });
            case 3 -> {
                p.setHealth(Math.min(p.getMaxHealth(), p.getHealth() + 6 + power / 10));
                burst(me.clone().add(0, 0.8, 0), Particle.HEART, 14, 0.6);
                sound = "entity.player.levelup";
            }
            case 4 -> {
                for (int i = 0; i < 24; i++) burst(me.clone().add(Math.cos(i / 3.8) * 4, -0.5, Math.sin(i / 3.8) * 4), Particle.SNOWFLAKE, 4, 0.2);
                near(p, me, 5).forEach(m -> { potion(m, "slowness", 4, 3); m.damage(power * 0.7, p); });
                sound = "block.glass.break";
            }
            case 5 -> {
                for (int i = 2; i <= 8; i += 2) burst(me.clone().add(look.clone().multiply(i)), Particle.FLAME, 30, i * 0.25);
                near(p, me.clone().add(look.clone().multiply(4)), 4).forEach(m -> m.damage(power, p));
                sound = "item.firecharge.use";
            }
            case 6 -> {
                int hits = 0;
                for (LivingEntity m : near(p, me, 6)) { m.damage(power * 0.6, p); hits++; }
                p.setHealth(Math.min(p.getMaxHealth(), p.getHealth() + hits * 2));
                burst(me, Particle.WITCH, 40, 2);
            }
            case 7 -> near(p, me, 6).forEach(m -> { m.damage(power * 0.7, p); m.setVelocity(new Vector(0, 1, 0)); });
            case 8 -> {
                Set<LivingEntity> hit = new HashSet<>();
                for (int i = 1; i <= 20; i++) {
                    Location at = me.clone().add(look.clone().multiply(i));
                    if (at.getBlock().getType().isSolid()) break;
                    burst(at, Particle.END_ROD, 3, 0.1);
                    hit.addAll(near(p, at, 1.2));
                }
                hit.forEach(m -> m.damage(power * 1.2, p));
                sound = "entity.blaze.shoot";
            }
            case 10 -> near(p, me, 10).stream().findFirst().ifPresentOrElse(m -> { // Shadow Strike
                Location behind = m.getLocation().subtract(m.getLocation().getDirection().setY(0).multiply(1.5));
                behind.setDirection(m.getLocation().toVector().subtract(behind.toVector()));
                if (!behind.getBlock().getType().isSolid()) p.teleport(behind);
                m.damage(power * 1.8, p);
                burst(behind, Particle.PORTAL, 40, 0.5);
            }, () -> msg(p, "&7No target nearby."));
            case 11 -> { // Void Burst: blink, then explode
                cast(p, 0, power);
                Location there = p.getLocation().add(0, 1, 0);
                burst(there, Particle.EXPLOSION, 10, 3);
                near(p, there, 7).forEach(m -> m.damage(power * 1.4, p));
                sound = "entity.generic.explode";
            }
            case 12 -> {
                Location spot = me.clone().add(look.clone().multiply(8));
                for (int i = 0; i < 5; i++) later(p, i * 5, () -> {
                    Location hitAt = spot.clone().add(Math.random() * 6 - 3, 0, Math.random() * 6 - 3);
                    burst(hitAt, Particle.FLAME, 50, 1);
                    burst(hitAt, Particle.EXPLOSION, 2, 0.5);
                    near(p, hitAt, 4).forEach(m -> m.damage(power * 0.6, p));
                });
                sound = "item.firecharge.use";
            }
            case 13 -> {
                List<LivingEntity> all = near(p, me, 9);
                all.forEach(m -> m.damage(power, p));
                p.setHealth(Math.min(p.getMaxHealth(), p.getHealth() + all.size() * 4));
                burst(me, Particle.SOUL, 80, 3);
            }
            case 14 -> {
                for (int i = 0; i < 5; i++) later(p, i * 4, () -> {
                    burst(p.getLocation().add(0, 1, 0), Particle.SWEEP_ATTACK, 8, 2);
                    near(p, p.getLocation(), 4).forEach(m -> { m.setNoDamageTicks(0); m.damage(power * 0.45, p); });
                });
                sound = "entity.player.attack.sweep";
            }
            case 15 -> {
                near(p, me, 8).forEach(m -> { potion(m, "slowness", 6, 6); m.damage(power * 0.6, p); burst(m.getLocation().add(0, 1, 0), Particle.SNOWFLAKE, 40, 0.6); });
                sound = "block.glass.break";
            }
            case 16 -> {
                for (int i = 0; i < 40; i++) burst(me.clone().add(Math.cos(i / 6.4) * 5, -0.5, Math.sin(i / 6.4) * 5), Particle.FLAME, 5, 0.2);
                near(p, me, 6).forEach(m -> { m.setFireTicks(100); m.damage(power, p); });
                sound = "item.firecharge.use";
            }
            case 17 -> {
                potion(p, "strength", 10, 1);
                potion(p, "speed", 10, 1);
                burst(me, Particle.HAPPY_VILLAGER, 40, 1.5);
                sound = "entity.ender_dragon.growl";
            }
            case 18 -> near(p, me, 14).stream().limit(8).forEach(m -> {
                m.getWorld().strikeLightningEffect(m.getLocation());
                m.damage(power, p);
            });
            case 19 -> {
                for (int i = 2; i <= 12; i += 2) burst(me.clone().add(look.clone().multiply(i)), Particle.WITCH, 50, i * 0.2);
                for (int i = 3; i <= 12; i += 4) near(p, me.clone().add(look.clone().multiply(i)), 3).forEach(m -> m.damage(power, p));
                sound = "entity.ender_dragon.shoot";
            }
            default -> {
                Location centre = me.clone().add(look.clone().multiply(6));
                burst(centre, Particle.PORTAL, 120, 1.5);
                near(p, centre, 7).forEach(m -> {
                    var pull = centre.toVector().subtract(m.getLocation().toVector());
                    if (pull.lengthSquared() > 0.1) m.setVelocity(pull.normalize().multiply(0.9));
                    m.damage(power * 0.6, p);
                });
            }
        }
        p.playSound(p.getLocation(), sound, 1, 1);
    }

    /** Delayed part of an ability; still counts as ability damage. */
    private void later(Player p, int ticks, Runnable action) {
        Bukkit.getScheduler().runTaskLater(mm, () -> {
            if (!p.isOnline() || !mm.sb.in(p)) return;
            casting = true;
            try { action.run(); } finally { casting = false; }
        }, ticks);
    }

    @EventHandler(ignoreCancelled = true) public void shoot(EntityShootBowEvent e) {
        int id = id(e.getBow());
        if (id >= 0) e.getProjectile().getPersistentDataContainer().set(tag, PersistentDataType.INTEGER, id);
    }

    @EventHandler public void noPlacing(BlockPlaceEvent e) { if (id(e.getItemInHand()) >= 0) e.setCancelled(true); }
}
