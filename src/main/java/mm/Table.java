package mm;

import static mm.MultiMode.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Custom enchanting table offering vanilla and Mixalmix enchants for XP levels. */
public class Table implements Listener {
    private final MultiMode mm;

    Table(MultiMode mm) {
        this.mm = mm;
        String name = mm.data.getString("sv.lobbyworld");
        World lobby = name == null ? null : Bukkit.getWorld(name);
        if (lobby != null && !mm.data.getBoolean("sv.tableplaced")) {
            Block b = lobby.getBlockAt(5, 101, 0);
            if (b.getType().isAir()) {
                b.setType(Material.ENCHANTING_TABLE);
                add(b);
            }
            mm.data.set("sv.tableplaced", true);
            mm.save();
        }
    }

    private static String id(Block b) { return b.getWorld().getName() + "," + b.getX() + "," + b.getY() + "," + b.getZ(); }

    private void add(Block b) {
        List<String> l = mm.data.getStringList("tables");
        if (!l.contains(id(b))) l.add(id(b));
        mm.data.set("tables", l);
        mm.save();
    }

    /** /etable [set|remove] */
    void command(Player p, String[] a) {
        if (!p.hasPermission("mixalmix.admin")) { msg(p, "&cUse the enchant table in the survival lobby."); return; }
        if (a.length == 0) { open(p); return; }
        Block b = p.getTargetBlockExact(5);
        if (b == null || b.getType() != Material.ENCHANTING_TABLE) { msg(p, "&cLook at an enchanting table."); return; }
        if (a[0].equalsIgnoreCase("set")) add(b);
        else {
            List<String> l = mm.data.getStringList("tables");
            l.remove(id(b));
            mm.data.set("tables", l);
            mm.save();
        }
        msg(p, "&aSaved.");
    }

    @EventHandler public void use(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null
                || e.getClickedBlock().getType() != Material.ENCHANTING_TABLE
                || !mm.data.getStringList("tables").contains(id(e.getClickedBlock()))) return;
        e.setCancelled(true);
        open(e.getPlayer());
    }

    // ---------- the placeable table item ----------
    private ItemStack tableItem() {
        ItemStack i = item(Material.ENCHANTING_TABLE, "&d&lMixalmix Enchant Table", "&7Place it, then right click");
        var m = i.getItemMeta();
        m.getPersistentDataContainer().set(MultiMode.key("etable"), org.bukkit.persistence.PersistentDataType.STRING, "1");
        i.setItemMeta(m);
        return i;
    }

    void give(Player admin, String name) {
        Player to = Bukkit.getPlayerExact(name);
        if (!admin.hasPermission("mixalmix.admin")) { msg(admin, "&cNo permission."); return; }
        if (to == null || !(mm.sv.in(to) || mm.sb.in(to))) { msg(admin, "&cThe player must be online in survival or SkyBlock."); return; }
        give(to, tableItem());
        msg(admin, "&aEnchant table given.");
    }

    private static void give(Player p, ItemStack i) { MultiMode.give(p, i); }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR) public void placed(org.bukkit.event.block.BlockPlaceEvent e) {
        var meta = e.getItemInHand().getItemMeta();
        if (meta != null && meta.getPersistentDataContainer().has(MultiMode.key("etable"), org.bukkit.persistence.PersistentDataType.STRING)) add(e.getBlock());
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH) public void broken(org.bukkit.event.block.BlockBreakEvent e) {
        List<String> l = mm.data.getStringList("tables");
        if (e.getBlock().getType() != Material.ENCHANTING_TABLE || !l.remove(id(e.getBlock()))) return;
        mm.data.set("tables", l);
        mm.save();
        e.setDropItems(false);
        e.getBlock().getWorld().dropItemNaturally(e.getBlock().getLocation(), tableItem());
    }

    // ---------- menu ----------
    private static final int[] BOOKS = {12, 13, 14, 15, 16, 21, 22, 23, 24, 25, 30, 31, 32, 33, 34};

    private record Offer(String name, List<String> lore, Runnable buy) {}

    void open(Player p) { open(p, 0); }

    @SuppressWarnings("deprecation")
    private void open(Player p, int page) {
        if (!(mm.sv.in(p) || mm.sb.in(p))) { msg(p, "&cThe enchant table works in survival and SkyBlock."); return; }
        ItemStack held = p.getInventory().getItemInMainHand();
        if (held.getType().isAir() || held.getAmount() != 1) { msg(p, "&cHold one item you want to enchant."); return; }
        List<Offer> offers = new ArrayList<>();
        for (Enchants.Type t : Enchants.Type.values()) {
            if (!mm.enchants.fits(t, held.getType())) continue;
            int now = mm.enchants.level(held, t), next = now + 1, cost = 10 * next;
            offers.add(new Offer("&d" + t.label, List.of("&7" + t.about, "&7Level: &f" + now + "/3", now >= 3 ? "&aMaxed" : "&eCost: " + cost + " XP levels"), () -> {
                ItemStack item = p.getInventory().getItemInMainHand();
                if (now >= 3 || item.getAmount() != 1 || !mm.enchants.fits(t, item.getType()) || mm.enchants.level(item, t) != now || !pay(p, cost)) return;
                mm.enchants.apply(item, t, next);
                done(p, page);
            }));
        }
        for (Enchantment en : Enchantment.values()) {
            if (!en.canEnchantItem(held)) continue;
            int now = held.getEnchantmentLevel(en), next = now + 1, cost = 5 * next;
            boolean clash = now == 0 && held.getEnchantments().keySet().stream().anyMatch(o -> en.conflictsWith(o));
            boolean maxed = now >= en.getMaxLevel();
            String[] words = en.getKey().getKey().split("_");
            for (int i = 0; i < words.length; i++) words[i] = Character.toUpperCase(words[i].charAt(0)) + words[i].substring(1);
            offers.add(new Offer("&c" + String.join(" ", words), List.of("&7Level: &f" + now + "/" + en.getMaxLevel(),
                    maxed ? "&aMaxed" : clash ? "&cClashes with another enchant" : "&eCost: " + cost + " XP levels"), () -> {
                ItemStack item = p.getInventory().getItemInMainHand();
                if (maxed || clash || item.getAmount() != 1 || !en.canEnchantItem(item) || item.getEnchantmentLevel(en) != now || !pay(p, cost)) return;
                item.addUnsafeEnchantment(en, next);
                done(p, page);
            }));
        }
        Menu m = new Menu("Enchant Item", 6).theme(Material.GRAY_STAINED_GLASS_PANE);
        ItemStack pane = item(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 54; i++) m.set(i, pane, null);
        m.set(19, held.clone(), null);
        m.set(28, item(Material.ENCHANTING_TABLE, "&aEnchant Table", "&7Click a book to add the next level"), null);
        for (int i = 0; i < BOOKS.length && page * BOOKS.length + i < offers.size(); i++) {
            Offer o = offers.get(page * BOOKS.length + i);
            m.set(BOOKS[i], item(Material.ENCHANTED_BOOK, o.name(), o.lore().toArray(new String[0])), e -> o.buy().run());
        }
        if (page > 0) m.set(8, item(Material.ARROW, "&ePrevious"), e -> open(p, page - 1));
        if (offers.size() > (page + 1) * BOOKS.length) m.set(26, item(Material.ARROW, "&eNext"), e -> open(p, page + 1));
        m.set(48, item(Material.BOOKSHELF, "&dYour XP level: " + p.getLevel()), null);
        m.set(49, item(Material.BARRIER, "&cClose"), e -> p.closeInventory());
        m.set(50, item(Material.BOOK, "&aHow it works", "&7Hold an item, then click a book"), null);
        m.open(p);
    }

    private boolean pay(Player p, int levels) {
        if (p.getGameMode() == GameMode.CREATIVE) return true;
        if (p.getLevel() < levels) { msg(p, "&cYou need " + levels + " XP levels."); return false; }
        p.setLevel(p.getLevel() - levels);
        return true;
    }

    private void done(Player p, int page) {
        p.playSound(p.getLocation(), "block.enchantment_table.use", 1, 1);
        open(p, page);
    }
}
