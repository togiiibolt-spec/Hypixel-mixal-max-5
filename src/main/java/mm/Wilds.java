package mm;

import static mm.MultiMode.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

/** Wand-placed mob spawns (graveyard levels, Nether and End mobs) and island jump pads. */
public class Wilds implements Listener {
    enum Mob {
        ZOMBIE(EntityType.ZOMBIE, "Zombie", Material.ROTTEN_FLESH, 5),
        SKELETON(EntityType.SKELETON, "Skeleton", Material.BONE, 6),
        SPIDER(EntityType.SPIDER, "Spider", Material.STRING, 6),
        ENDERMAN(EntityType.ENDERMAN, "Enderman", Material.ENDER_PEARL, 15),
        BLAZE(EntityType.BLAZE, "Blaze", Material.BLAZE_ROD, 14),
        MAGMA_CUBE(EntityType.MAGMA_CUBE, "Magma Cube", Material.MAGMA_CREAM, 10),
        WITHER_SKELETON(EntityType.WITHER_SKELETON, "Wither Skeleton", Material.COAL, 18),
        PIGLIN_BRUTE(EntityType.PIGLIN_BRUTE, "Piglin Brute", Material.RAW_GOLD, 22),
        GHAST(EntityType.GHAST, "Ghast", Material.GHAST_TEAR, 30);

        final EntityType type; final String label; final Material drop; final int coins;
        Mob(EntityType type, String label, Material drop, int coins) { this.type = type; this.label = label; this.drop = drop; this.coins = coins; }

        static Mob of(EntityType t) {
            for (Mob m : values()) if (m.type == t) return m;
            return ZOMBIE;
        }
        static Mob named(String s) {
            for (Mob m : values()) if (m.name().equalsIgnoreCase(s)) return m;
            return null;
        }
    }

    private final MultiMode mm;
    private final NamespacedKey wandTag, mobKey, spawnKey;
    private final Map<UUID, Location> padStart = new HashMap<>();
    private final Set<UUID> flying = new HashSet<>();

    Wilds(MultiMode mm) {
        this.mm = mm;
        wandTag = MultiMode.key("sbwand");
        mobKey = MultiMode.key("sbmob");
        spawnKey = MultiMode.key("sbspawn");
        Bukkit.getScheduler().runTaskTimer(mm, this::spawn, 100, 60);
        Bukkit.getScheduler().runTaskTimer(mm, this::markers, 20, 10);
    }

    // ---------- wands ----------
    private ItemStack wand(String data, String name, String... lore) {
        ItemStack i = item(Material.BLAZE_ROD, name, lore);
        ItemMeta m = i.getItemMeta();
        m.getPersistentDataContainer().set(wandTag, PersistentDataType.STRING, data);
        i.setItemMeta(m);
        return i;
    }

    private String wandData(ItemStack i) {
        return i == null || !i.hasItemMeta() ? null : i.getItemMeta().getPersistentDataContainer().get(wandTag, PersistentDataType.STRING);
    }

    /** /sb graveyard <level> | wand mob <type> <level> | wand jump */
    void command(Player p, String[] a) {
        if (!p.hasPermission("mixalmix.admin")) { msg(p, "&cNo permission."); return; }
        if (!mm.sb.in(p)) { msg(p, "&cStand in SkyBlock first (/sb)."); return; }
        String sub = a[0].toLowerCase();
        if (sub.equals("wand") && a.length == 2 && a[1].equalsIgnoreCase("jump")) {
            give(p, wand("jump", "&a&lJump Pad Wand", "&7Right click the start block, then the landing block", "&7Left click a start block to remove"));
            return;
        }
        Mob mob = null;
        String level = "";
        if (sub.equals("graveyard")) { mob = Mob.ZOMBIE; level = a.length > 1 ? a[a.length - 1] : "1"; }
        else if (a.length == 4 && a[1].equalsIgnoreCase("mob")) { mob = Mob.named(a[2]); level = a[3]; }
        if (mob == null || !level.matches("[1-9]\\d?")) {
            msg(p, "/sb graveyard <level> | /sb wand jump | /sb wand mob <type> <level>");
            msg(p, "Types: " + String.join(", ", Arrays.stream(Mob.values()).map(m -> m.name().toLowerCase()).toList()));
            return;
        }
        give(p, wand("mob:" + mob.name() + ":" + level, "&c&l" + mob.label + " Spawn Wand &7Lv " + level,
                "&7Right click a block: add a spawn", "&7Left click: remove spawns nearby"));
    }

    @EventHandler public void use(PlayerInteractEvent e) {
        String data = wandData(e.getItem());
        if (data == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        Block b = e.getClickedBlock();
        if (b == null || e.getHand() != EquipmentSlot.HAND || !mm.sb.in(p) || !p.hasPermission("mixalmix.admin")) return;
        boolean add = e.getAction() == Action.RIGHT_CLICK_BLOCK;
        Location above = b.getLocation().add(0.5, 1, 0.5);
        if (data.equals("jump")) {
            List<String> pads = mm.data.getStringList("sb.pads");
            if (!add) {
                pads.removeIf(s -> near(loc(s.split("\\|")[0]), above, 2));
                padStart.remove(p.getUniqueId());
                msg(p, "Pads here removed.");
            } else if (!padStart.containsKey(p.getUniqueId())) {
                padStart.put(p.getUniqueId(), above);
                msg(p, "&aStart set. Now right click the landing block.");
                return;
            } else {
                Location from = padStart.remove(p.getUniqueId());
                if (!from.getWorld().equals(above.getWorld()) || from.distance(above) > 500) { msg(p, "&cSame world, at most 500 blocks."); return; }
                pads.add(loc(from) + "|" + loc(above));
                msg(p, "&aJump pad saved.");
            }
            mm.data.set("sb.pads", pads);
        } else {
            String[] w = data.split(":");
            List<String> spawns = mm.data.getStringList("sb.spawns");
            if (add) {
                spawns.add(w[1] + ";" + w[2] + ";" + loc(above));
                msg(p, "&aSpawn " + spawns.size() + " added.");
            } else {
                int before = spawns.size();
                spawns.removeIf(s -> near(loc(s.split(";")[2]), above, 3));
                msg(p, "Removed " + (before - spawns.size()) + " spawn(s).");
            }
            mm.data.set("sb.spawns", spawns);
        }
        mm.save();
    }

    @EventHandler(priority = EventPriority.LOWEST) public void noBreak(BlockBreakEvent e) {
        if (wandData(e.getPlayer().getInventory().getItemInMainHand()) != null) e.setCancelled(true);
    }

    private static boolean near(Location a, Location b, double r) {
        return a != null && a.getWorld().equals(b.getWorld()) && a.distanceSquared(b) <= r * r;
    }

    /** Shows saved spots to whoever holds a wand, and a little sparkle on every pad. */
    private void markers() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!mm.sb.in(p)) continue;
            for (String s : mm.data.getStringList("sb.pads")) {
                Location from = loc(s.split("\\|")[0]);
                if (near(from, p.getLocation(), 40)) p.spawnParticle(Particle.END_ROD, from, 5, 0.4, 0.2, 0.4, 0.01);
            }
            if (wandData(p.getInventory().getItemInMainHand()) == null) continue;
            for (String s : mm.data.getStringList("sb.spawns")) {
                Location at = loc(s.split(";")[2]);
                if (near(at, p.getLocation(), 40)) p.spawnParticle(Particle.FLAME, at, 8, 0.1, 0.4, 0.1, 0);
            }
        }
    }

    // ---------- spawning ----------
    private void spawn() {
        for (String s : mm.data.getStringList("sb.spawns")) {
            String[] a = s.split(";");
            Location at = loc(a[2]);
            Mob mob = Mob.named(a[0]);
            if (at == null || mob == null) continue;
            if (at.getWorld().getPlayers().stream().noneMatch(p -> p.getLocation().distanceSquared(at) < 900)) continue;
            String id = a[2];
            long alive = at.getWorld().getNearbyEntities(at, 24, 16, 24).stream()
                    .filter(x -> id.equals(x.getPersistentDataContainer().get(spawnKey, PersistentDataType.STRING))).count();
            if (alive >= (mob == Mob.GHAST ? 1 : 2)) continue;
            Entity entity = at.getWorld().spawnEntity(mob == Mob.GHAST ? at.clone().add(0, 6, 0) : at, mob.type);
            if (!(entity instanceof LivingEntity living)) continue;
            int level = Integer.parseInt(a[1]);
            living.getPersistentDataContainer().set(mobKey, PersistentDataType.INTEGER, level);
            living.getPersistentDataContainer().set(spawnKey, PersistentDataType.STRING, id);
            living.setCustomName(color("&8[Lv " + level + "] &c" + mob.label));
            living.setCustomNameVisible(true);
            living.setRemoveWhenFarAway(true);
            if (living instanceof Slime slime) slime.setSize(3);
            if (living instanceof PiglinAbstract piglin) piglin.setImmuneToZombification(true);
        }
    }

    private boolean ours(Entity e) { return e != null && e.getPersistentDataContainer().has(mobKey, PersistentDataType.INTEGER); }

    // Nether and End mobs must never damage the hub itself
    @EventHandler public void grief(EntityChangeBlockEvent e) { if (ours(e.getEntity())) e.setCancelled(true); }
    @EventHandler public void ignite(BlockIgniteEvent e) {
        if (mm.sb.isSb(e.getBlock().getWorld()) && e.getCause() != BlockIgniteEvent.IgniteCause.FLINT_AND_STEEL) e.setCancelled(true);
    }
    @EventHandler public void explode(EntityExplodeEvent e) { if (mm.sb.isSb(e.getEntity().getWorld())) e.blockList().clear(); }
    @EventHandler public void split(SlimeSplitEvent e) { if (ours(e.getEntity())) e.setCancelled(true); }

    // ---------- jump pads ----------
    @EventHandler public void step(PlayerMoveEvent e) {
        Location to = e.getTo();
        Player p = e.getPlayer();
        if (to == null || flying.contains(p.getUniqueId()) || !mm.sb.in(p)
                || (to.getBlockX() == e.getFrom().getBlockX() && to.getBlockZ() == e.getFrom().getBlockZ())) return;
        for (String s : mm.data.getStringList("sb.pads")) {
            String[] a = s.split("\\|");
            Location from = loc(a[0]), end = loc(a[1]);
            if (from == null || end == null || !from.getWorld().equals(to.getWorld()) || Math.abs(to.getX() - from.getX()) > 1.2
                    || Math.abs(to.getZ() - from.getZ()) > 1.2 || Math.abs(to.getY() - from.getY()) > 1.5) continue;
            fly(p, end);
            return;
        }
    }

    private void fly(Player p, Location end) {
        flying.add(p.getUniqueId());
        Location start = p.getLocation();
        double distance = start.distance(end), height = Math.max(5, distance / 5);
        int ticks = (int) Math.max(20, distance / 1.2);
        p.playSound(start, "entity.firework_rocket.launch", 1, 1);
        new BukkitRunnable() {
            int t;
            @Override public void run() {
                if (!p.isOnline() || !p.getWorld().equals(end.getWorld())) { flying.remove(p.getUniqueId()); cancel(); return; }
                double f = Math.min(1.0, ++t / (double) ticks);
                Location at = start.clone().add(end.toVector().subtract(start.toVector()).multiply(f));
                at.add(0, 4 * height * f * (1 - f), 0);
                at.setYaw(p.getLocation().getYaw());
                at.setPitch(p.getLocation().getPitch());
                p.setFallDistance(0);
                p.teleport(at);
                p.getWorld().spawnParticle(Particle.END_ROD, at, 3, 0.2, 0.2, 0.2, 0.01);
                if (f >= 1) {
                    flying.remove(p.getUniqueId());
                    p.setVelocity(new org.bukkit.util.Vector());
                    cancel();
                }
            }
        }.runTaskTimer(mm, 1, 1);
    }

    @EventHandler public void quit(PlayerQuitEvent e) {
        padStart.remove(e.getPlayer().getUniqueId());
        flying.remove(e.getPlayer().getUniqueId());
    }
}
