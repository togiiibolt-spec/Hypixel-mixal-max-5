package mm;

import static mm.MultiMode.*;
import java.io.File;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Original SkyBlock mode: private islands, a hub with a mine and zombie area, its own inventory and coins. */
public class SkyBlock implements Listener {
    private static final Set<Material> MINEABLE = EnumSet.of(Material.STONE, Material.COBBLESTONE, Material.COAL_ORE, Material.IRON_ORE,
            Material.GOLD_ORE, Material.LAPIS_ORE, Material.REDSTONE_ORE, Material.DIAMOND_ORE, Material.EMERALD_ORE, Material.OBSIDIAN);

    private final MultiMode mm;
    final SbShop shop;
    private final NamespacedKey mobKey;
    private final Map<Location, Material> mined = new HashMap<>();

    SkyBlock(MultiMode mm) {
        this.mm = mm;
        mobKey = MultiMode.key("sbmob");
        shop = new SbShop(mm, this);
        for (String w : worlds()) MultiMode.voidWorld(w);
        Bukkit.getScheduler().runTaskTimer(mm, this::zombies, 100, 100);
        Bukkit.getScheduler().runTaskTimer(mm, this::stats, 20, 30);
    }

    // ---------- worlds ----------
    private List<String> worlds() { return mm.data.getStringList("sb.worlds"); }
    boolean isSb(World w) { return worlds().contains(w.getName()); }
    boolean in(Player p) { return isSb(p.getWorld()); }
    private World islands() { String n = mm.data.getString("sb.world"); return n == null ? null : Bukkit.getWorld(n); }
    Location hub() { return loc(mm.data.getString("sb.hub")); }

    long coins(UUID id) { return mm.data.getLong("sbcoins." + id); }
    void coins(UUID id, long add) { mm.data.set("sbcoins." + id, coins(id) + add); mm.later(); }

    // ---------- travel ----------
    void enter(Player p) {
        if (hub() == null) { msg(p, "&cSkyBlock isn't set up. OP: /sb create <world>"); return; }
        if (mm.pvp.busy(p)) return;
        mm.bw.leave(p, false);
        p.teleport(hub());
        p.sendTitle(color("&b&lSKYBLOCK"), color("&7/sb for your menu"), 5, 40, 10);
    }

    void home(Player p) {
        if (islands() == null || !in(p)) { msg(p, "&cGo to SkyBlock first (/sb hub)."); return; }
        int index = mm.data.getInt("sb.island." + p.getUniqueId(), -1);
        if (index < 0) {
            index = mm.data.getInt("sb.next");
            mm.data.set("sb.next", index + 1);
            mm.data.set("sb.island." + p.getUniqueId(), index);
            build(index);
            mm.save();
        }
        p.setFallDistance(0);
        p.teleport(center(index).add(0.5, 1, 0.5));
    }

    private Location center(int i) { return new Location(islands(), 400 + (i % 20) * 200, 100, 400 + (i / 20) * 200); }

    private void build(int i) {
        Location c = center(i);
        World w = c.getWorld();
        int x = c.getBlockX(), z = c.getBlockZ();
        for (int a = -3; a <= 3; a++)
            for (int b = -3; b <= 3; b++) {
                w.getBlockAt(x + a, 100, z + b).setType(Material.GRASS_BLOCK);
                w.getBlockAt(x + a, 99, z + b).setType(Material.DIRT);
                w.getBlockAt(x + a, 98, z + b).setType(Material.DIRT);
            }
        for (int a = -2; a <= 2; a++)
            for (int b = -2; b <= 2; b++)
                for (int y = 104; y <= 105; y++) w.getBlockAt(x + 2 + a, y, z + 2 + b).setType(Material.OAK_LEAVES);
        for (int y = 101; y <= 104; y++) w.getBlockAt(x + 2, y, z + 2).setType(Material.OAK_LOG);
        Block chest = w.getBlockAt(x - 2, 101, z);
        chest.setType(Material.CHEST);
        ((Chest) chest.getState()).getBlockInventory().addItem(new ItemStack(Material.LAVA_BUCKET), new ItemStack(Material.ICE, 2),
                new ItemStack(Material.OAK_SAPLING, 3), new ItemStack(Material.WHEAT_SEEDS, 8), new ItemStack(Material.BONE_MEAL, 8),
                new ItemStack(Material.STONE_PICKAXE), new ItemStack(Material.STONE_SWORD), new ItemStack(Material.BREAD, 16));
    }

    private void platform(World w, int cx, int cz, int r, Material m) {
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++) w.getBlockAt(cx + x, 100, cz + z).setType(m, false);
    }

    /** A new void world with a ready hub: bots, a mine pit and a zombie ground. */
    private void create(Player p, String name) {
        if (mm.data.getString("sb.world") != null) { msg(p, "&cSkyBlock already exists. Change its hub with /sb set hub <map>."); return; }
        if (mm.badWorldName(p, name)) return;
        World w = MultiMode.voidWorld(name);
        platform(w, 0, 0, 10, Material.STONE_BRICKS);
        platform(w, 22, 0, 8, Material.STONE);
        platform(w, -22, 0, 8, Material.COARSE_DIRT);
        for (int i = 11; i <= 13; i++) { platform(w, i, 0, 1, Material.OAK_PLANKS); platform(w, -i, 0, 1, Material.OAK_PLANKS); }
        Material[] ores = {Material.COAL_ORE, Material.COAL_ORE, Material.IRON_ORE, Material.GOLD_ORE, Material.LAPIS_ORE,
                Material.REDSTONE_ORE, Material.DIAMOND_ORE, Material.EMERALD_ORE, Material.COBBLESTONE, Material.STONE};
        Random r = new Random(7);
        for (int x = 19; x <= 27; x += 2)
            for (int z = -6; z <= 6; z += 2)
                for (int y = 101; y <= 102; y++) w.getBlockAt(x, y, z).setType(ores[r.nextInt(ores.length)], false);
        w.setSpawnLocation(0, 101, 0);
        List<String> list = worlds();
        list.add(name);
        mm.data.set("sb.worlds", list);
        mm.data.set("sb.world", name);
        mm.data.set("sb.hub", loc(new Location(w, 0.5, 101, 0.5)));
        zone("mine", new Location(w, 22.5, 101, 0.5), 9, 1);
        zone("zombie", new Location(w, -22.5, 101, 0.5), 8, 1);
        mm.spawnBot(new Location(w, 4.5, 101, 6.5, 180, 0), "sb_bazaar", "Steve");
        mm.spawnBot(new Location(w, 0.5, 101, 7.5, 180, 0), "sb_armor", "Alex");
        mm.spawnBot(new Location(w, -3.5, 101, 6.5, 180, 0), "sb_quests", "Steve");
        mm.spawnBot(new Location(w, 0.5, 101, -6.5), "sb_home", "Alex");
        mm.spawnBot(new Location(w, 7.5, 101, 3.5, 90, 0), "sb_auction", "Steve");
        mm.spawnBot(new Location(w, -6.5, 101, 3.5, -90, 0), "sb_weapons", "Alex");
        mm.save();
        msg(p, "&aSkyBlock created. Use /sb to go there.");
    }

    /** Uses one of the /map worlds as the SkyBlock hub. */
    private void setHub(Player p, String map) {
        if (islands() == null) { msg(p, "&cRun /sb create <world> first."); return; }
        Location spawn = loc(mm.data.getString("maps." + map + ".spawn"));
        if (spawn == null) { msg(p, "&cUse a map name from /map."); return; }
        World w = spawn.getWorld();
        if (mm.isLobby(w) || mm.sv.isSv(w)) { msg(p, "&cThat map is already a lobby. Import a second copy."); return; }
        if (!isSb(w) && !w.getPlayers().isEmpty()) { msg(p, "&cEveryone must leave that map first."); return; }
        List<String> list = worlds();
        if (!list.contains(w.getName())) list.add(w.getName());
        mm.data.set("sb.worlds", list);
        mm.data.set("sb.hub", loc(spawn));
        mm.data.set("maps." + map, null);
        mm.save();
        msg(p, "&aHub changed. In /sb hub, place bots with /sb set npc, and zones with /sb set mine|zombie.");
    }

    // ---------- zones ----------
    private void zone(String type, Location at, int radius, int level) {
        List<String> z = mm.data.getStringList("sb.zones");
        z.add(type + ";" + radius + ";" + level + ";" + loc(at));
        mm.data.set("sb.zones", z);
    }

    /** Returns "type;radius;level;location" of the zone containing l, or null. */
    private String[] zoneAt(Location l, String type) {
        for (String s : mm.data.getStringList("sb.zones")) {
            String[] a = s.split(";");
            Location c = loc(a[3]);
            int r = Integer.parseInt(a[1]);
            if (a[0].equals(type) && c != null && c.getWorld().equals(l.getWorld())
                    && Math.abs(l.getX() - c.getX()) <= r && Math.abs(l.getZ() - c.getZ()) <= r && Math.abs(l.getY() - c.getY()) <= r) return a;
        }
        return null;
    }

    private void zombies() {
        for (String s : mm.data.getStringList("sb.zones")) {
            String[] a = s.split(";");
            Location c = loc(a[3]);
            if (!a[0].equals("zombie") || c == null) continue;
            int r = Integer.parseInt(a[1]), level = Integer.parseInt(a[2]);
            if (c.getWorld().getPlayers().stream().noneMatch(p -> p.getLocation().distanceSquared(c) < 900)) continue;
            long alive = c.getWorld().getNearbyEntities(c, r + 8, 8, r + 8).stream()
                    .filter(e -> e.getPersistentDataContainer().has(mobKey, PersistentDataType.INTEGER)).count();
            if (alive >= 6) continue;
            Random random = new Random();
            Location at = c.clone().add(random.nextInt(r + 1) - r / 2.0, 0, random.nextInt(r + 1) - r / 2.0);
            Zombie z = c.getWorld().spawn(at, Zombie.class);
            z.getPersistentDataContainer().set(mobKey, PersistentDataType.INTEGER, level);
            z.getEquipment().setHelmet(new ItemStack(level > 5 ? Material.DIAMOND_HELMET : level > 2 ? Material.IRON_HELMET : Material.LEATHER_HELMET));
            z.getEquipment().setHelmetDropChance(0);
            z.setCustomName(color("&8[Lv " + level + "] &cZombie"));
            z.setCustomNameVisible(true);
            z.setRemoveWhenFarAway(true);
        }
    }

    // ---------- commands ----------
    void command(Player p, String[] a) {
        String sub = a.length > 0 ? a[0].toLowerCase() : "";
        if (mm.minions.command(p, a)) return;
        switch (sub) {
            case "" -> { if (in(p)) shop.menu(p); else enter(p); return; }
            case "hub" -> { enter(p); return; }
            case "home", "island" -> { home(p); return; }
            case "bazaar" -> { mm.bazaar.open(p); return; }
            case "ah" -> { mm.auction.command(p, a); return; }
            case "weapons" -> { mm.weapons.shop(p, 0); return; }
            case "armor" -> { shop.armor(p, 0); return; }
            case "quests" -> { shop.quests(p); return; }
            case "minions" -> { mm.minions.shop(p); return; }
            case "skills" -> { shop.skills(p); return; }
        }
        if (!p.hasPermission("mixalmix.admin")) { msg(p, "/sb | hub | home | bazaar | armor | quests"); return; }
        if (sub.equals("heads")) { mm.heads.load(); msg(p, mm.heads.textures.size() + " heads loaded."); mm.heads.menu(p, 0); return; }
        if (sub.equals("sethead") && a.length > 2 && a[1].matches("[1-9]|[1-4]\\d|5[0-7]")) {
            String name = String.join(" ", Arrays.copyOfRange(a, 2, a.length));
            String match = mm.heads.textures.keySet().stream().filter(n -> n.equalsIgnoreCase(name)).findFirst().orElse(null);
            if (match == null) { msg(p, "&cNo head with that name. See /sb heads."); return; }
            mm.data.set("sb.sethead." + (Integer.parseInt(a[1]) - 1), match);
            mm.save();
            msg(p, "&aSet " + a[1] + " now wears " + match + ". Buy it again to see it.");
            return;
        }
        if (sub.equals("give") && a.length == 3 && a[1].equalsIgnoreCase("et")) { mm.table.give(p, a[2]); return; }
        if (sub.equals("set") && a.length > 1 && a[1].equalsIgnoreCase("et")) { mm.table.command(p, new String[]{"set"}); return; }
        if (sub.equals("graveyard") || sub.equals("wand")) { mm.wilds.command(p, a); return; }
        if (sub.equals("create") && a.length == 2) { create(p, a[1].toLowerCase()); return; }
        if (sub.equals("set") && a.length >= 2) {
            String what = a[1].toLowerCase(), arg = a.length > 2 ? a[2].toLowerCase() : "";
            if (what.equals("hub")) { setHub(p, arg); return; }
            if (what.equals("joinbot")) {
                if (in(p) || mm.sv.in(p)) { msg(p, "&cStand in the main lobby or a map."); return; }
                mm.spawnBot(p.getLocation(), "sbjoin", p.getName());
                msg(p, "&aSkyBlock join bot placed.");
                return;
            }
            if (!in(p)) { msg(p, "&cStand in SkyBlock for this."); return; }
            if (what.equals("npc") && List.of("bazaar", "armor", "quests", "home", "auction", "weapons").contains(arg)) {
                mm.spawnBot(p.getLocation(), "sb_" + arg, p.getName());
            } else if (what.equals("spawn")) {
                mm.data.set("sb.hub", loc(p.getLocation()));
            } else if ((what.equals("mine") || what.equals("zombie")) && arg.matches("\\d{1,2}")) {
                int level = a.length > 3 && a[3].matches("\\d{1,2}") ? Math.max(1, Integer.parseInt(a[3])) : 1;
                zone(what, p.getLocation(), Math.max(2, Integer.parseInt(arg)), level);
            } else {
                msg(p, "/sb set hub <map> | joinbot | spawn | npc <bazaar|auction|armor|weapons|quests|home> | et | mine <radius> | zombie <radius> [level]");
                return;
            }
            mm.save();
            msg(p, "&aSaved.");
        } else if (sub.equals("removezone")) {
            List<String> z = mm.data.getStringList("sb.zones");
            boolean done = z.removeIf(s -> {
                Location c = loc(s.split(";")[3]);
                return c != null && c.getWorld().equals(p.getWorld()) && c.distanceSquared(p.getLocation()) < 144;
            });
            mm.data.set("sb.zones", z);
            mm.save();
            msg(p, done ? "Zone removed." : "&cNo zone centre within 12 blocks.");
        } else if (sub.equals("coins") && a.length == 3 && Bukkit.getPlayerExact(a[1]) != null && a[2].matches("-?\\d{1,9}")) {
            coins(Bukkit.getPlayerExact(a[1]).getUniqueId(), Long.parseLong(a[2]));
            msg(p, "&aCoins added.");
        } else if (sub.equals("quest")) {
            shop.questAdmin(p, a);
        } else msg(p, "/sb create <world> | set ... | removezone | coins <player> <amount> | quest add|remove");
    }

    // ---------- separate inventory ----------
    private File file(Player p) { return new File(mm.getDataFolder(), "profiles/sb_" + p.getUniqueId() + ".yml"); }

    // saving runs before the survival handler and restoring runs after it, so the two never mix
    @EventHandler(priority = EventPriority.LOWEST) public void leaving(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (!isSb(e.getFrom()) || in(p)) return;
        p.closeInventory();
        YamlConfiguration y = new YamlConfiguration();
        y.set("stored", true);
        y.set("items", Arrays.asList(p.getInventory().getContents()));
        y.set("level", p.getLevel());
        y.set("exp", p.getExp());
        mm.saveYaml(y, file(p));
        p.getInventory().clear();
        p.setLevel(0);
        p.setExp(0);
        p.removePotionEffect(org.bukkit.potion.PotionEffectType.getByKey(NamespacedKey.minecraft("health_boost")));
        heal(p);
        p.setGameMode(GameMode.ADVENTURE);
        p.saveData();
    }

    @EventHandler(priority = EventPriority.HIGHEST) public void arriving(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (isSb(e.getFrom()) || !in(p)) return;
        restore(p);
        p.saveData();
    }

    private void restore(Player p) {
        p.getInventory().clear();
        heal(p);
        p.setGameMode(GameMode.SURVIVAL);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file(p));
        if (!y.getBoolean("stored")) return;
        p.getInventory().setContents(y.getList("items").toArray(new ItemStack[0]));
        p.setLevel(y.getInt("level"));
        p.setExp((float) y.getDouble("exp"));
        y.set("stored", false);
        mm.saveYaml(y, file(p));
    }

    @EventHandler public void joined(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (in(p) && Arrays.stream(p.getInventory().getContents()).anyMatch(i -> i != null && i.hasItemMeta()
                && i.getItemMeta().getPersistentDataContainer().has(mm.itemKey, PersistentDataType.STRING))) restore(p);
    }

    // ---------- armour stats ----------
    private void stats() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!in(p)) continue;
            int extra = shop.stats(p)[0] / 4; // each level of health boost is 4 health
            var type = org.bukkit.potion.PotionEffectType.getByKey(NamespacedKey.minecraft("health_boost"));
            if (extra > 0) p.addPotionEffect(new org.bukkit.potion.PotionEffect(type, 100, Math.min(extra, 20) - 1, true, false));
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH) public void combat(EntityDamageEvent e) {
        if (!isSb(e.getEntity().getWorld())) return;
        if (e instanceof EntityDamageByEntityEvent by) {
            Player attacker = by.getDamager() instanceof Player d ? d
                    : by.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player d ? d : null;
            if (attacker != null) {
                if (e.getEntity() instanceof Player) { e.setCancelled(true); return; }
                Integer lv = e.getEntity().getPersistentDataContainer().get(mobKey, PersistentDataType.INTEGER);
                double dmg = mm.weapons.damage(attacker, by.getDamager(), e.getDamage()) * (1 + shop.stats(attacker)[2] / 100.0);
                e.setDamage(lv == null ? dmg : dmg / (1 + (lv - 1) * 0.4)); // higher levels are tougher
            }
        }
        if (!(e.getEntity() instanceof Player p)) return;
        if (e instanceof EntityDamageByEntityEvent by) {
            Integer lv = by.getDamager().getPersistentDataContainer().get(mobKey, PersistentDataType.INTEGER);
            if (lv != null) e.setDamage(e.getDamage() * (1 + (lv - 1) * 0.35));
        }
        e.setDamage(e.getDamage() * 100.0 / (100 + shop.stats(p)[1]));
        if (e.getFinalDamage() >= p.getHealth()) {
            e.setCancelled(true);
            heal(p);
            long lost = coins(p.getUniqueId()) / 20;
            coins(p.getUniqueId(), -lost);
            p.teleport(hub());
            msg(p, "&cYou died and lost " + lost + " coins. Your items are safe.");
        }
    }

    @EventHandler public void kill(EntityDeathEvent e) {
        Integer lv = e.getEntity().getPersistentDataContainer().get(mobKey, PersistentDataType.INTEGER);
        if (lv == null) return;
        Wilds.Mob mob = Wilds.Mob.of(e.getEntityType());
        e.getDrops().clear();
        e.getDrops().add(new ItemStack(mob.drop, 1 + lv / 3));
        e.setDroppedExp(mob.coins * lv);
        Player k = e.getEntity().getKiller();
        if (k == null || !in(k)) return;
        long reward = (long) mob.coins * lv * (100 + shop.stats(k)[4]) / 100;
        coins(k.getUniqueId(), reward);
        shop.progress(k, "kill", mob.name().toLowerCase(), 1);
        shop.train(k, "combat", mob.coins * lv);
    }

    @EventHandler public void burn(EntityCombustEvent e) {
        if (e.getEntity().getPersistentDataContainer().has(mobKey, PersistentDataType.INTEGER)) e.setCancelled(true);
    }

    // ---------- building rules ----------
    private boolean builder(Player p) { return p.getGameMode() == GameMode.CREATIVE && p.hasPermission("mixalmix.admin"); }

    boolean ownIsland(Player p, Location l) {
        int i = mm.data.getInt("sb.island." + p.getUniqueId(), -1);
        if (i < 0 || !l.getWorld().equals(islands())) return false;
        Location c = center(i);
        return Math.abs(l.getBlockX() - c.getBlockX()) <= 80 && Math.abs(l.getBlockZ() - c.getBlockZ()) <= 80;
    }

    @EventHandler(ignoreCancelled = true) public void breaking(BlockBreakEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        if (!in(p) || builder(p)) return;
        if (ownIsland(p, b.getLocation())) {
            if (b.getType() == Material.COBBLESTONE) {
                shop.progress(p, "mine", "COBBLESTONE", 1);
                shop.train(p, "mining", 1);
            } else if (b.getBlockData() instanceof org.bukkit.block.data.Ageable crop && crop.getAge() == crop.getMaximumAge()) {
                shop.train(p, "farming", 4);
            }
            return;
        }
        e.setCancelled(true);
        Material type = b.getType();
        if (!MINEABLE.contains(type) || zoneAt(b.getLocation(), "mine") == null) return;
        ItemStack tool = p.getInventory().getItemInMainHand();
        Collection<ItemStack> drops = b.getDrops(tool);
        if (drops.isEmpty()) { msg(p, "&cYou need a better pickaxe."); return; }
        Location where = b.getLocation();
        mined.put(where, type);
        b.setType(Material.BEDROCK, false);
        int fortune = shop.stats(p)[3];
        for (ItemStack d : drops) {
            d.setAmount(d.getAmount() + (new Random().nextInt(100) < fortune ? d.getAmount() : 0));
            give(p, d);
        }
        p.giveExp(2);
        coins(p.getUniqueId(), 1);
        shop.progress(p, "mine", type.name(), 1);
        shop.train(p, "mining", type == Material.STONE || type == Material.COBBLESTONE ? 1 : 5);
        Bukkit.getScheduler().runTaskLater(mm, () -> {
            Material back = mined.remove(where);
            if (back != null) where.getBlock().setType(back, false);
        }, 200);
    }

    @EventHandler(ignoreCancelled = true) public void place(BlockPlaceEvent e) {
        if (in(e.getPlayer()) && !builder(e.getPlayer()) && !ownIsland(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true) public void bucket(PlayerBucketEmptyEvent e) {
        if (in(e.getPlayer()) && !builder(e.getPlayer()) && !ownIsland(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true) public void fill(PlayerBucketFillEvent e) {
        if (in(e.getPlayer()) && !builder(e.getPlayer()) && !ownIsland(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true) public void open(PlayerInteractEvent e) {
        if (e.getClickedBlock() == null || e.getAction() != Action.RIGHT_CLICK_BLOCK || !in(e.getPlayer()) || builder(e.getPlayer())) return;
        if (e.getClickedBlock().getState() instanceof org.bukkit.block.Container && !ownIsland(e.getPlayer(), e.getClickedBlock().getLocation())) e.setCancelled(true);
    }

    // ender chests are shared by the whole server, so they stay shut here to keep the modes separate
    @EventHandler public void enderChest(org.bukkit.event.inventory.InventoryOpenEvent e) {
        if (e.getInventory().getType() == org.bukkit.event.inventory.InventoryType.ENDER_CHEST && e.getPlayer() instanceof Player p && in(p)) {
            e.setCancelled(true);
            msg(p, "&cEnder chests are disabled in SkyBlock.");
        }
    }

    @EventHandler public void move(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (e.getTo() == null || e.getTo().getY() > 40 || !in(p)) return;
        p.setFallDistance(0);
        if (p.getWorld().equals(islands()) && mm.data.getInt("sb.island." + p.getUniqueId(), -1) >= 0
                && Math.abs(e.getTo().getX()) > 200) home(p);
        else p.teleport(hub());
    }

    @EventHandler public void portal(PlayerPortalEvent e) { if (isSb(e.getFrom().getWorld())) e.setCancelled(true); }

    void shutdown() {
        mined.forEach((l, m) -> l.getBlock().setType(m, false));
        mined.clear();
    }
}
