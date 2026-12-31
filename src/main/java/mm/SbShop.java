package mm;

import static mm.MultiMode.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;

/** SkyBlock menus: 50 armour sets, tools, the bazaar and daily quests. */
public class SbShop implements org.bukkit.event.Listener {
    private static final String[] SETS = {
            "Pebble", "Miner", "Sprout", "Scout", "Hunter", "Coalheart", "Timber", "Fisher", "Copperguard", "Rookie",
            "Ironclad", "Quartz", "Lapis", "Redline", "Marsh", "Dune", "Glacier", "Gravekeeper", "Lantern", "Bramble",
            "Goldrush", "Ember", "Tide", "Gale", "Thorn", "Obsidian", "Amethyst", "Raven", "Coral", "Basalt",
            "Diamondback", "Phantom", "Tempest", "Magma", "Frostbite", "Venomfang", "Solstice", "Eclipse", "Runic", "Titan",
            "Emerald King", "Starfall", "Voidwalker", "Phoenix", "Leviathan", "Aurora", "Colossus", "Chronos", "Nebula", "Sovereign",
            "Necron", "Golden Necron", "Diamond Necron", "Wither", "Maxor", "Storm", "Goldor"};
    private static final String[] RARITY = {"&fCommon", "&aUncommon", "&9Rare", "&5Epic", "&6Legendary", "&dMythic"};
    private static final String[] STYLE = {"Vitality", "Guardian", "Berserker", "Prospector", "Slayer"};
    private static final String[] PARTS = {"HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS"};

    private final MultiMode mm;
    private final SkyBlock sb;
    private final NamespacedKey tag;

    SbShop(MultiMode mm, SkyBlock sb) {
        this.mm = mm;
        this.sb = sb;
        tag = MultiMode.key("sbgear");
        if (!mm.data.contains("sb.quests")) {
            quest("stone", "mine", "COBBLESTONE", 64, 200);
            quest("coal", "mine", "COAL_ORE", 30, 300);
            quest("iron", "mine", "IRON_ORE", 20, 500);
            quest("gold", "mine", "GOLD_ORE", 15, 700);
            quest("diamond", "mine", "DIAMOND_ORE", 10, 1500);
            quest("zombie1", "kill", "zombie", 10, 250);
            quest("zombie2", "kill", "zombie", 50, 1500);
            mm.data.set("sb.starter", true);
            mm.save();
        }
    }

    // ---------- armour ----------
    private long price(int set) { return 200L * (set + 1) * (1 + set / 10); }

    /** health, defense, strength, mining fortune %, coin bonus % for one piece */
    private int[] pieceStats(int set) {
        int[] s = {1 + set / 8, 3 + set * 2, 1 + set / 3, 0, 0};
        switch (set % 5) {
            case 0 -> s[0] += 2 + set / 10;
            case 1 -> s[1] += 5 + set;
            case 2 -> s[2] += 3 + set / 2;
            case 3 -> s[3] = 3 + set / 4;
            default -> s[4] = 5 + set / 3;
        }
        return s;
    }

    private ItemStack piece(int set, int part) {
        int[] s = pieceStats(set);
        String rarity = RARITY[set / 10];
        List<String> lore = new ArrayList<>(List.of("&7Health: &a+" + s[0], "&7Defense: &a+" + s[1], "&7Strength: &c+" + s[2]));
        if (s[3] > 0) lore.add("&7Mining Fortune: &6+" + s[3] + "%");
        if (s[4] > 0) lore.add("&7Zombie Coins: &6+" + s[4] + "%");
        lore.add("&7Full set of " + STYLE[set % 5] + ": &e+25% stats");
        lore.add(rarity.toUpperCase().replace("&F", "&f").replace("&A", "&a"));
        lore.add("&bFull set: sneak + swap hands (F) for " + ABILITY[set % 5]);
        String title = rarity.substring(0, 2) + SETS[set] + " " + PARTS[part].charAt(0) + PARTS[part].substring(1).toLowerCase();
        String texture = part == 0 ? mm.heads.forSet(set, SETS[set]) : null;
        ItemStack i = texture != null ? mm.heads.head(texture, title, lore.toArray(new String[0]))
                : item(Material.valueOf("LEATHER_" + PARTS[part]), title, lore.toArray(new String[0]));
        ItemMeta m = i.getItemMeta();
        if (m instanceof LeatherArmorMeta leather) leather.setColor(Color.fromRGB(java.awt.Color.HSBtoRGB(set * 0.137f % 1, 0.45f + set % 3 * 0.25f, 1f - set % 4 * 0.18f) & 0xFFFFFF));
        m.setUnbreakable(true);
        m.getPersistentDataContainer().set(tag, PersistentDataType.INTEGER, set);
        i.setItemMeta(m);
        return i;
    }

    /** Totals for the armour being worn. */
    int[] stats(Player p) {
        int[] total = new int[5];
        int first = -1, worn = 0;
        boolean same = true;
        for (ItemStack i : p.getInventory().getArmorContents()) {
            if (i == null || !i.hasItemMeta()) continue;
            Integer set = i.getItemMeta().getPersistentDataContainer().get(tag, PersistentDataType.INTEGER);
            if (set == null || set < 0 || set >= SETS.length) continue;
            if (first < 0) first = set;
            same &= set == first;
            worn++;
            int[] s = pieceStats(set);
            for (int k = 0; k < 5; k++) total[k] += s[k];
        }
        if (worn == 4 && same) for (int k = 0; k < 5; k++) total[k] = total[k] * 5 / 4;
        total[0] += level(p, "farming") / 2;
        total[2] += level(p, "combat");
        total[3] += level(p, "mining");
        return total;
    }

    boolean pay(Player p, long cost) {
        if (!sb.in(p)) { msg(p, "&cGo to SkyBlock first."); return false; }
        if (sb.coins(p.getUniqueId()) < cost) { msg(p, "&cYou need " + cost + " coins."); return false; }
        sb.coins(p.getUniqueId(), -cost);
        return true;
    }

    void armor(Player p, int page) {
        if (!sb.in(p)) { msg(p, "&cGo to SkyBlock first."); return; }
        Menu m = new Menu("Armour Shop " + (page + 1) + "/3", 6).theme(Material.CYAN_STAINED_GLASS_PANE);
        for (int slot = 0; slot < 25 && page * 25 + slot < SETS.length; slot++) {
            int set = page * 25 + slot;
            ItemStack icon = piece(set, 0);
            ItemMeta meta = icon.getItemMeta();
            List<String> lore = new ArrayList<>(meta.getLore());
            lore.add(color("&eFull set: " + price(set) + " coins"));
            lore.add(color("&7Click to buy all 4 pieces"));
            meta.setLore(lore);
            icon.setItemMeta(meta);
            m.set(9 + slot / 7 * 9 + 1 + slot % 7, icon, e -> {
                if (!pay(p, price(set))) return;
                for (int part = 0; part < 4; part++) give(p, piece(set, part));
                msg(p, "&aBought the " + SETS[set] + " set.");
            });
        }
        if (page > 0) m.set(48, item(Material.ARROW, "&ePrevious page"), e -> armor(p, page - 1));
        m.set(49, item(Material.IRON_PICKAXE, "&bTools & weapons"), e -> tools(p));
        if (page < 2) m.set(50, item(Material.ARROW, "&eNext page"), e -> armor(p, page + 1));
        m.set(53, item(Material.DIAMOND_SWORD, "&c&lWeapons & wands"), e -> mm.weapons.shop(p, 0));
        m.open(p);
    }

    private void tools(Player p) {
        Menu m = new Menu("Tools", 4).theme(Material.CYAN_STAINED_GLASS_PANE);
        Material[] swords = {Material.STONE_SWORD, Material.IRON_SWORD, Material.GOLDEN_SWORD, Material.DIAMOND_SWORD, Material.NETHERITE_SWORD};
        Material[] picks = {Material.STONE_PICKAXE, Material.IRON_PICKAXE, Material.GOLDEN_PICKAXE, Material.DIAMOND_PICKAXE, Material.NETHERITE_PICKAXE};
        long[] cost = {100, 800, 2500, 8000, 30000};
        for (int n = 0; n < 5; n++) {
            int tier = n;
            for (Material type : new Material[]{swords[n], picks[n]}) {
                boolean sword = type == swords[n];
                ItemStack i = item(type, RARITY[n].substring(0, 2) + (sword ? "Hub Blade " : "Hub Drill ") + (n + 1), "&eCost: " + cost[n] + " coins");
                ItemMeta meta = i.getItemMeta();
                meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft(sword ? "sharpness" : "efficiency")), tier + 1, true);
                meta.setUnbreakable(true);
                i.setItemMeta(meta);
                m.set((sword ? 11 : 20) + n, i, e -> {
                    if (!pay(p, cost[tier])) return;
                    ItemStack got = i.clone();
                    ItemMeta gm = got.getItemMeta();
                    gm.setLore(null);
                    got.setItemMeta(gm);
                    give(p, got);
                });
            }
        }
        m.set(31, item(Material.ARROW, "&7Back"), e -> armor(p, 0));
        m.open(p);
    }

    // ---------- quests ----------
    private void quest(String id, String type, String target, int amount, long reward) {
        mm.data.set("sb.quests." + id, type + ";" + target + ";" + amount + ";" + reward);
    }

    private Set<String> quests() {
        var s = mm.data.getConfigurationSection("sb.quests");
        return s == null ? new LinkedHashSet<>() : s.getKeys(false);
    }

    private static long today() { return System.currentTimeMillis() / 86_400_000L; }

    private String progressPath(Player p, String id) { return "sbq." + p.getUniqueId() + "." + today() + "." + id; }

    void progress(Player p, String type, String target, int by) {
        for (String id : quests()) {
            String[] q = mm.data.getString("sb.quests." + id).split(";");
            if (!q[0].equals(type) || !q[1].equals(target)) continue;
            int now = mm.data.getInt(progressPath(p, id));
            int goal = Integer.parseInt(q[2]);
            if (now < 0 || now >= goal) continue;
            mm.data.set(progressPath(p, id), now + by);
            if (now + by >= goal) msg(p, "&a&lQuest complete! &7Claim it in the quest menu.");
            mm.later();
        }
    }

    void quests(Player p) {
        if (!sb.in(p)) { msg(p, "&cGo to SkyBlock first."); return; }
        Menu m = new Menu("Daily Quests", 6).theme(Material.LIME_STAINED_GLASS_PANE);
        int n = 0;
        for (String id : quests()) {
            if (n >= 28) break;
            String[] q = mm.data.getString("sb.quests." + id).split(";");
            int now = mm.data.getInt(progressPath(p, id)), goal = Integer.parseInt(q[2]);
            boolean claimed = now < 0, ready = now >= goal;
            m.set(10 + n / 7 * 9 + n % 7, item(claimed ? Material.LIME_DYE : ready ? Material.CHEST : Material.PAPER,
                    "&e&l" + id, "&7" + (q[0].equals("kill") ? "Kill " : "Mine ") + goal + " " + q[1].toLowerCase().replace('_', ' '),
                    "&7Progress: &f" + (claimed ? goal : Math.min(now, goal)) + "/" + goal, "&6Reward: " + q[3] + " coins",
                    claimed ? "&aDone for today" : ready ? "&e&lClick to claim" : ""), e -> {
                int current = mm.data.getInt(progressPath(p, id));
                if (current < goal || !sb.in(p)) return;
                mm.data.set(progressPath(p, id), -1);
                sb.coins(p.getUniqueId(), Long.parseLong(q[3]));
                mm.save();
                quests(p);
            });
            n++;
        }
        m.open(p);
    }

    /** /sb quest add <id> <mine|kill> <material|zombie> <amount> <reward>, or remove <id> */
    void questAdmin(Player p, String[] a) {
        if (a.length == 3 && a[1].equalsIgnoreCase("remove") && a[2].matches("[A-Za-z0-9_-]{1,24}")) {
            mm.data.set("sb.quests." + a[2], null);
        } else if (a.length == 7 && a[1].equalsIgnoreCase("add") && a[2].matches("[A-Za-z0-9_-]{1,24}")
                && (a[3].equals("mine") || a[3].equals("kill")) && a[5].matches("[1-9]\\d{0,5}") && a[6].matches("\\d{1,8}")) {
            Material target = Material.matchMaterial(a[4]);
            if (a[3].equals("mine") && target == null) { msg(p, "&cUnknown block."); return; }
            if (a[3].equals("kill") && Wilds.Mob.named(a[4]) == null) { msg(p, "&cUnknown mob."); return; }
            quest(a[2], a[3], a[3].equals("kill") ? a[4].toLowerCase() : target.name(), Integer.parseInt(a[5]), Long.parseLong(a[6]));
        } else {
            msg(p, "/sb quest add <id> <mine|kill> <block|mob> <amount> <coins> | remove <id>");
            return;
        }
        mm.save();
        msg(p, "&aSaved.");
    }

    // ---------- skills ----------
    int level(Player p, String skill) { return (int) Math.min(50, Math.sqrt(mm.data.getLong("sbskill." + p.getUniqueId() + "." + skill) / 50.0)); }

    void train(Player p, String skill, int xp) {
        int before = level(p, skill);
        String path = "sbskill." + p.getUniqueId() + "." + skill;
        mm.data.set(path, mm.data.getLong(path) + xp);
        mm.later();
        if (level(p, skill) > before) {
            p.sendTitle(color("&b&l" + skill.toUpperCase() + " " + level(p, skill)), color("&7Skill level up"), 5, 30, 10);
            p.playSound(p.getLocation(), "entity.player.levelup", 1, 1);
        }
    }

    void skills(Player p) {
        if (!sb.in(p)) { msg(p, "&cGo to SkyBlock first."); return; }
        new Menu("Skills", 3).theme(Material.CYAN_STAINED_GLASS_PANE)
                .set(11, item(Material.STONE_PICKAXE, "&b&lMining " + level(p, "mining"), "&7+1% Mining Fortune per level"), null)
                .set(13, item(Material.STONE_SWORD, "&c&lCombat " + level(p, "combat"), "&7+1 Strength per level"), null)
                .set(15, item(Material.WHEAT, "&a&lFarming " + level(p, "farming"), "&7+1 Health every 2 levels"), null)
                .open(p);
    }

    // ---------- full set abilities ----------
    private static final String[] ABILITY = {"Second Wind", "Bulwark", "Rage Burst", "Ore Rush", "Grave Sweep"};
    private final Map<UUID, Long> used = new HashMap<>();

    private int fullSet(Player p) {
        int first = -1;
        for (ItemStack i : p.getInventory().getArmorContents()) {
            Integer set = i == null || !i.hasItemMeta() ? null : i.getItemMeta().getPersistentDataContainer().get(tag, PersistentDataType.INTEGER);
            if (set == null || (first >= 0 && set != first)) return -1;
            first = set;
        }
        return first;
    }

    private void potion(Player p, String key, int seconds, int amplifier) {
        var type = org.bukkit.potion.PotionEffectType.getByKey(NamespacedKey.minecraft(key));
        if (type != null) p.addPotionEffect(new org.bukkit.potion.PotionEffect(type, seconds * 20, amplifier));
    }

    @org.bukkit.event.EventHandler public void ability(org.bukkit.event.player.PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        if (!p.isSneaking() || !sb.in(p)) return;
        int set = fullSet(p);
        if (set < 0 || set >= SETS.length) return;
        e.setCancelled(true);
        long wait = used.getOrDefault(p.getUniqueId(), 0L) + 30_000 - System.currentTimeMillis();
        if (wait > 0) { msg(p, "&cAbility ready in " + (wait / 1000 + 1) + "s."); return; }
        used.put(p.getUniqueId(), System.currentTimeMillis());
        int power = set / 10;
        switch (set % 5) {
            case 0 -> potion(p, "regeneration", 6 + power, 2);
            case 1 -> potion(p, "resistance", 6 + power, 1);
            case 2 -> potion(p, "strength", 8 + power, 1);
            case 3 -> potion(p, "haste", 10 + power * 2, 2);
            default -> {
                for (var x : p.getNearbyEntities(6, 3, 6))
                    if (x instanceof org.bukkit.entity.Zombie z) z.damage(10 + power * 8, p);
            }
        }
        p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation().add(0, 1, 0), 60, 0.5, 0.8, 0.5, 0.15);
        p.playSound(p.getLocation(), "entity.evoker.cast_spell", 1, 1);
        msg(p, "&b" + ABILITY[set % 5] + "!");
    }

    @org.bukkit.event.EventHandler public void noPlacing(org.bukkit.event.block.BlockPlaceEvent e) {
        ItemStack i = e.getItemInHand();
        if (i.hasItemMeta() && i.getItemMeta().getPersistentDataContainer().has(tag, PersistentDataType.INTEGER)) e.setCancelled(true);
    }

    // ---------- main menu ----------
    void menu(Player p) {
        int[] s = stats(p);
        new Menu("SkyBlock", 5).theme(Material.CYAN_STAINED_GLASS_PANE)
                .set(4, item(Material.NETHER_STAR, "&b&l" + p.getName(), "&7Coins: &6" + sb.coins(p.getUniqueId()), "&7Health: &a+" + s[0],
                        "&7Defense: &a" + s[1], "&7Strength: &c" + s[2], "&7Mining Fortune: &6" + s[3] + "%"), null)
                .set(19, item(Material.GRASS_BLOCK, "&a&lMy Island"), e -> { p.closeInventory(); sb.home(p); })
                .set(21, item(Material.BEACON, "&b&lHub", "&7Mine and zombie area"), e -> { p.closeInventory(); sb.enter(p); })
                .set(23, item(Material.GOLD_INGOT, "&6&lBazaar"), e -> mm.bazaar.open(p))
                .set(25, item(Material.DIAMOND_CHESTPLATE, "&d&lArmour Shop", "&757 sets"), e -> armor(p, 0))
                .set(31, item(Material.WRITABLE_BOOK, "&e&lQuests"), e -> quests(p))
                .set(29, item(Material.ARMOR_STAND, "&b&lMinions", "&7Helpers for your island"), e -> mm.minions.shop(p))
                .set(33, item(Material.EXPERIENCE_BOTTLE, "&a&lSkills"), e -> skills(p))
                .set(39, item(Material.GOLD_BLOCK, "&6&lAuction House"), e -> mm.auction.open(p))
                .set(41, item(Material.DIAMOND_SWORD, "&c&lWeapons & Wands"), e -> mm.weapons.shop(p, 0))
                .open(p);
    }
}
