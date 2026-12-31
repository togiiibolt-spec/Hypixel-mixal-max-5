package mm;

import static mm.MultiMode.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/** Island helpers that gather over time, plus SkyBlock portals and warps. */
public class Minions implements Listener {
    enum Kind {
        COBBLE(Material.COBBLESTONE, Material.STONE_PICKAXE, 15, 1000),
        COAL(Material.COAL, Material.STONE_PICKAXE, 30, 3000),
        IRON(Material.RAW_IRON, Material.IRON_PICKAXE, 60, 8000),
        GOLD(Material.RAW_GOLD, Material.GOLDEN_PICKAXE, 80, 12000),
        DIAMOND(Material.DIAMOND, Material.DIAMOND_PICKAXE, 300, 50000),
        WHEAT(Material.WHEAT, Material.IRON_HOE, 25, 2000),
        OAK(Material.OAK_LOG, Material.IRON_AXE, 30, 2500),
        ZOMBIE(Material.ROTTEN_FLESH, Material.IRON_SWORD, 30, 3000);

        final Material makes, tool; final int seconds; final long price;
        Kind(Material makes, Material tool, int seconds, long price) { this.makes = makes; this.tool = tool; this.seconds = seconds; this.price = price; }
        String label() { return name().charAt(0) + name().substring(1).toLowerCase() + " Minion"; }
    }

    private static final int MAX = 5;
    private final MultiMode mm;
    private final SkyBlock sb;
    private final NamespacedKey itemTag, standTag;
    private final Map<UUID, Long> warped = new HashMap<>();

    Minions(MultiMode mm, SkyBlock sb) {
        this.mm = mm;
        this.sb = sb;
        itemTag = MultiMode.key("minionitem");
        standTag = MultiMode.key("minion");
        Bukkit.getScheduler().runTaskTimer(mm, this::animate, 20, 20);
    }

    // ---------- items and stats ----------
    private ItemStack minionItem(Kind k, int level) {
        ItemStack i = item(k.tool, "&b&l" + k.label() + " &7Lv " + level, "&7Right click a block on your island", "&7Makes " + pretty(k.makes));
        ItemMeta m = i.getItemMeta();
        m.getPersistentDataContainer().set(itemTag, PersistentDataType.STRING, k.name() + ":" + level);
        i.setItemMeta(m);
        return i;
    }

    private static int interval(Kind k, int level) { return Math.max(5, k.seconds * (10 - (level - 1)) / 10); }
    private static int capacity(int level) { return 64 * level; }

    private int owned(UUID id) {
        var s = mm.data.getConfigurationSection("sb.minions");
        return s == null ? 0 : (int) s.getKeys(false).stream().filter(k -> id.toString().equals(s.getString(k + ".owner"))).count();
    }

    /** Adds what was made since the last look; works while the owner is offline. */
    private int stored(String path) {
        Kind k = Kind.valueOf(mm.data.getString(path + ".kind"));
        int level = mm.data.getInt(path + ".level"), have = mm.data.getInt(path + ".stored");
        long last = mm.data.getLong(path + ".last"), step = interval(k, level) * 1000L, made = (System.currentTimeMillis() - last) / step;
        if (made > 0) {
            have = (int) Math.min(capacity(level), have + made);
            mm.data.set(path + ".stored", have);
            mm.data.set(path + ".last", last + made * step);
            mm.later();
        }
        return have;
    }

    // ---------- shop ----------
    void shop(Player p) {
        if (!sb.in(p)) { msg(p, "&cGo to SkyBlock first."); return; }
        Menu m = new Menu("Minion Shop", 4).theme(Material.LIGHT_BLUE_STAINED_GLASS_PANE);
        int n = 0;
        for (Kind k : Kind.values()) {
            m.set(10 + n / 7 * 9 + n % 7, item(k.tool, "&b&l" + k.label(), "&7Makes " + pretty(k.makes), "&7Every " + k.seconds + "s",
                    "&6Price: " + k.price + " coins"), e -> {
                if (!sb.in(p) || sb.coins(p.getUniqueId()) < k.price) { msg(p, "&cNot enough coins."); return; }
                sb.coins(p.getUniqueId(), -k.price);
                give(p, minionItem(k, 1));
            });
            n++;
        }
        m.set(31, item(Material.OAK_SIGN, "&7Placed: " + owned(p.getUniqueId()) + "/" + MAX), null);
        m.open(p);
    }

    @EventHandler public void place(PlayerInteractEvent e) {
        ItemStack held = e.getItem();
        if (held == null || !held.hasItemMeta() || e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        String data = held.getItemMeta().getPersistentDataContainer().get(itemTag, PersistentDataType.STRING);
        if (data == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        Location at = e.getClickedBlock().getRelative(e.getBlockFace()).getLocation().add(0.5, 0, 0.5);
        if (e.getHand() != EquipmentSlot.HAND || !sb.in(p) || !sb.ownIsland(p, at)) { msg(p, "&cPlace minions on your own island."); return; }
        if (owned(p.getUniqueId()) >= MAX) { msg(p, "&cYou can place " + MAX + " minions."); return; }
        String[] a = data.split(":");
        Kind k = Kind.valueOf(a[0]);
        String id = UUID.randomUUID().toString(), path = "sb.minions." + id;
        ArmorStand s = at.getWorld().spawn(at, ArmorStand.class);
        s.setSmall(true);
        s.setArms(true);
        s.setBasePlate(false);
        s.setGravity(false);
        s.getEquipment().setHelmet(mm.heads.head(mm.heads.forSet(k.ordinal(), k.name()), k.label()));
        s.getEquipment().setChestplate(new ItemStack(Material.LEATHER_CHESTPLATE));
        s.getEquipment().setLeggings(new ItemStack(Material.LEATHER_LEGGINGS));
        s.getEquipment().setBoots(new ItemStack(Material.LEATHER_BOOTS));
        s.getEquipment().setItemInMainHand(new ItemStack(k.tool));
        s.setCustomName(color("&b" + k.label()));
        s.setCustomNameVisible(true);
        s.getPersistentDataContainer().set(standTag, PersistentDataType.STRING, id);
        mm.data.set(path + ".owner", p.getUniqueId().toString());
        mm.data.set(path + ".kind", k.name());
        mm.data.set(path + ".level", Integer.parseInt(a[1]));
        mm.data.set(path + ".stored", 0);
        mm.data.set(path + ".last", System.currentTimeMillis());
        mm.save();
        held.setAmount(held.getAmount() - 1);
    }

    private String idOf(Entity e) { return e.getPersistentDataContainer().get(standTag, PersistentDataType.STRING); }

    @EventHandler public void click(PlayerInteractAtEntityEvent e) {
        String id = idOf(e.getRightClicked());
        if (id == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        String path = "sb.minions." + id;
        if (!mm.data.contains(path)) { e.getRightClicked().remove(); return; }
        if (!p.getUniqueId().toString().equals(mm.data.getString(path + ".owner")) && !p.hasPermission("mixalmix.admin")) { msg(p, "&cNot your minion."); return; }
        menu(p, (ArmorStand) e.getRightClicked(), id);
    }

    private void menu(Player p, ArmorStand stand, String id) {
        String path = "sb.minions." + id;
        if (!mm.data.contains(path) || !sb.in(p)) return;
        Kind k = Kind.valueOf(mm.data.getString(path + ".kind"));
        int level = mm.data.getInt(path + ".level"), have = stored(path);
        long cost = k.price * level;
        new Menu(k.label() + " Lv " + level, 3).theme(Material.LIGHT_BLUE_STAINED_GLASS_PANE)
                .set(11, item(k.makes, "&a&lCollect", "&7Stored: &f" + have + "/" + capacity(level)), e -> {
                    if (!mm.data.contains(path)) return;
                    int now = stored(path);
                    if (now > 0) give(p, new ItemStack(k.makes, now));
                    mm.data.set(path + ".stored", 0);
                    mm.save();
                    menu(p, stand, id);
                })
                .set(13, item(Material.EXPERIENCE_BOTTLE, "&e&lUpgrade", level >= MAX ? "&aMax level" : "&6Cost: " + cost + " coins",
                        "&7Faster, and holds 64 more"), e -> {
                    if (!mm.data.contains(path) || mm.data.getInt(path + ".level") != level || level >= MAX) return;
                    if (sb.coins(p.getUniqueId()) < cost) { msg(p, "&cNot enough coins."); return; }
                    stored(path);
                    sb.coins(p.getUniqueId(), -cost);
                    mm.data.set(path + ".level", level + 1);
                    mm.save();
                    menu(p, stand, id);
                })
                .set(15, item(Material.BARRIER, "&c&lPick up", "&7Also collects what it holds"), e -> {
                    p.closeInventory();
                    if (!mm.data.contains(path)) return;
                    int now = stored(path);
                    mm.data.set(path, null);
                    mm.save();
                    stand.remove();
                    if (now > 0) give(p, new ItemStack(k.makes, now));
                    give(p, minionItem(k, level));
                })
                .open(p);
    }

    @EventHandler public void noTake(PlayerArmorStandManipulateEvent e) { if (idOf(e.getRightClicked()) != null) e.setCancelled(true); }
    @EventHandler public void noHurt(EntityDamageEvent e) { if (idOf(e.getEntity()) != null) e.setCancelled(true); }

    private int beat;
    private void animate() {
        beat++;
        for (World w : Bukkit.getWorlds()) {
            if (!sb.isSb(w) || w.getPlayers().isEmpty()) continue;
            for (ArmorStand s : w.getEntitiesByClass(ArmorStand.class)) {
                if (idOf(s) == null) continue;
                s.setRightArmPose(new org.bukkit.util.EulerAngle(Math.toRadians(beat % 2 == 0 ? -90 : -20), 0, 0));
            }
        }
    }

    // ---------- portals and warps ----------
    @EventHandler public void portal(PlayerMoveEvent e) {
        Location to = e.getTo();
        if (to == null || (to.getBlockX() == e.getFrom().getBlockX() && to.getBlockZ() == e.getFrom().getBlockZ())) return;
        Player p = e.getPlayer();
        if (sb.in(p) || mm.pvp.busy(p)) return;
        for (String s : mm.data.getStringList("sb.portals")) {
            String[] a = s.split(";");
            Location c = loc(a[1]);
            int r = Integer.parseInt(a[0]);
            if (c == null || !c.getWorld().equals(to.getWorld()) || Math.abs(to.getX() - c.getX()) > r
                    || Math.abs(to.getZ() - c.getZ()) > r || Math.abs(to.getY() - c.getY()) > 3) continue;
            if (System.currentTimeMillis() - warped.getOrDefault(p.getUniqueId(), 0L) < 3000) return;
            warped.put(p.getUniqueId(), System.currentTimeMillis());
            // next tick: teleporting inside a move event is unreliable
            Bukkit.getScheduler().runTask(mm, () -> sb.enter(p));
            return;
        }
    }

    /** /sb set portal|warp, removeportal, warp */
    boolean command(Player p, String[] a) {
        String sub = a.length > 0 ? a[0].toLowerCase() : "";
        if (sub.equals("warp") || sub.equals("warps")) {
            var s = mm.data.getConfigurationSection("sb.warps");
            Location to = a.length > 1 ? loc(mm.data.getString("sb.warps." + a[1].toLowerCase())) : null;
            if (to != null && sb.in(p)) p.teleport(to);
            else msg(p, "Warps (use in SkyBlock with /sb warp <name>): " + (s == null ? "none" : String.join(", ", s.getKeys(false))));
            return true;
        }
        if (!p.hasPermission("mixalmix.admin")) return false;
        List<String> portals = mm.data.getStringList("sb.portals");
        if (sub.equals("removeportal")) {
            portals.removeIf(s -> {
                Location c = loc(s.split(";")[1]);
                return c != null && c.getWorld().equals(p.getWorld()) && c.distanceSquared(p.getLocation()) < 64;
            });
        } else if (sub.equals("set") && a.length > 1 && a[1].equalsIgnoreCase("portal")) {
            if (sb.in(p)) { msg(p, "&cStand outside SkyBlock, inside your portal frame."); return true; }
            int r = a.length > 2 && a[2].matches("[1-9]") ? Integer.parseInt(a[2]) : 1;
            portals.add(r + ";" + loc(p.getLocation()));
        } else if (sub.equals("set") && a.length > 2 && a[1].equalsIgnoreCase("warp") && a[2].matches("[A-Za-z0-9_-]{1,20}")) {
            if (!sb.in(p)) { msg(p, "&cStand in SkyBlock."); return true; }
            mm.data.set("sb.warps." + a[2].toLowerCase(), loc(p.getLocation()));
        } else return false;
        mm.data.set("sb.portals", portals);
        mm.save();
        msg(p, "&aSaved.");
        return true;
    }
}
