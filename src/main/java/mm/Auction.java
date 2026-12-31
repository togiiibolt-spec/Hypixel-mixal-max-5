package mm;

import static mm.MultiMode.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** SkyBlock auction house (buy it now). Uses SkyBlock coins and items only. */
public class Auction {
    private static final String[] TABS = {"Weapons", "Armour", "Tools", "Consumables", "Blocks", "Everything"};
    private static final Material[] ICONS = {Material.GOLDEN_SWORD, Material.DIAMOND_CHESTPLATE, Material.FLOWER_POT,
            Material.APPLE, Material.COBBLESTONE, Material.STICK};
    private static final int[] GRID = {11, 12, 13, 14, 15, 16, 20, 21, 22, 23, 24, 25, 29, 30, 31, 32, 33, 34, 38, 39, 40, 41, 42, 43};
    private static final int MAX = 7;
    private final MultiMode mm;

    Auction(MultiMode mm) { this.mm = mm; }

    private static int category(ItemStack i) {
        Material m = i.getType();
        String n = m.name();
        if (n.endsWith("_SWORD") || m == Material.BOW || m == Material.BLAZE_ROD) return 0;
        if (n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS") || m == Material.PLAYER_HEAD) return 1;
        if (n.endsWith("_PICKAXE") || n.endsWith("_AXE") || n.endsWith("_HOE") || n.endsWith("_SHOVEL")) return 2;
        if (m.isEdible()) return 3;
        return m.isBlock() ? 4 : 5;
    }

    /** /sb ah [sell <price>] */
    void command(Player p, String[] a) {
        if (a.length == 3 && a[1].equalsIgnoreCase("sell")) list(p, a[2]);
        else open(p);
    }

    void open(Player p) { browse(p, 5, 0, false, false); }

    private List<String> keys() {
        var s = mm.data.getConfigurationSection("sb.ah");
        return s == null ? new ArrayList<>() : new ArrayList<>(s.getKeys(false));
    }

    private void browse(Player p, int tab, int page, boolean cheapest, boolean mine) {
        if (!mm.sb.in(p)) { msg(p, "&cGo to SkyBlock first (/sb)."); return; }
        List<String> keys = keys();
        keys.removeIf(k -> {
            ItemStack i = mm.data.getItemStack("sb.ah." + k + ".item");
            return i == null || (tab != 5 && category(i) != tab)
                    || (mine && !p.getUniqueId().toString().equals(mm.data.getString("sb.ah." + k + ".seller")));
        });
        if (cheapest) keys.sort(Comparator.comparingLong(k -> mm.data.getLong("sb.ah." + k + ".price")));
        Menu m = new Menu("Auctions Browser", 6).theme(Material.ORANGE_STAINED_GLASS_PANE);
        ItemStack edge = item(Material.ORANGE_STAINED_GLASS_PANE, " ");
        for (int i = 1; i < 9; i++) m.set(i, edge, null);
        for (int i : new int[]{10, 17, 19, 26, 28, 35, 37, 44, 46, 47}) m.set(i, edge, null);
        for (int t = 0; t < TABS.length; t++) {
            int chosen = t;
            m.set(t * 9, item(ICONS[t], "&6&l" + TABS[t], t == tab ? "&aViewing" : "&eClick to view"), e -> browse(p, chosen, 0, cheapest, mine));
        }
        for (int n = 0; n < GRID.length && page * GRID.length + n < keys.size(); n++) {
            String path = "sb.ah." + keys.get(page * GRID.length + n);
            ItemStack stored = mm.data.getItemStack(path + ".item"), icon = stored.clone();
            ItemMeta meta = icon.getItemMeta();
            List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
            boolean own = p.getUniqueId().toString().equals(mm.data.getString(path + ".seller"));
            lore.add("");
            lore.add(color("&7Seller: &f" + Bukkit.getOfflinePlayer(UUID.fromString(mm.data.getString(path + ".seller"))).getName()));
            lore.add(color("&7Buy it now: &6" + mm.data.getLong(path + ".price")));
            lore.add(color(own ? "&eClick to take it back" : "&eClick to view"));
            meta.setLore(lore);
            icon.setItemMeta(meta);
            m.set(GRID[n], icon, e -> confirm(p, path, tab));
        }
        m.set(48, item(Material.OAK_SIGN, "&a&lSell an item", "&7Or: /sb ah sell <price>", "&7Sells the item in your hand"),
                e -> mm.ask(p, "Price for the item in your hand?", text -> list(p, text)));
        if (page > 0) m.set(49, item(Material.ARROW, "&ePrevious page"), e -> browse(p, tab, page - 1, cheapest, mine));
        m.set(50, item(Material.HOPPER, "&a&lSort: " + (cheapest ? "Lowest price" : "Listed order")), e -> browse(p, tab, 0, !cheapest, mine));
        m.set(51, item(Material.ENDER_EYE, "&a&lShow: " + (mine ? "My auctions" : "All auctions")), e -> browse(p, tab, 0, cheapest, !mine));
        m.set(52, item(Material.GOLD_INGOT, "&6&lCoins: " + mm.sb.coins(p.getUniqueId())), null);
        if (keys.size() > (page + 1) * GRID.length) m.set(53, item(Material.ARROW, "&eNext page"), e -> browse(p, tab, page + 1, cheapest, mine));
        m.open(p);
    }

    private void confirm(Player p, String path, int tab) {
        if (!mm.sb.in(p) || !mm.data.contains(path)) { msg(p, "&cThat item is gone."); browse(p, tab, 0, false, false); return; }
        UUID seller = UUID.fromString(mm.data.getString(path + ".seller"));
        long price = mm.data.getLong(path + ".price");
        boolean own = seller.equals(p.getUniqueId());
        ItemStack item = mm.data.getItemStack(path + ".item");
        new Menu(own ? "Cancel auction" : "Confirm purchase", 3).theme(Material.ORANGE_STAINED_GLASS_PANE)
                .set(13, item.clone(), null)
                .set(11, item(Material.LIME_WOOL, own ? "&a&lTake it back" : "&a&lBuy for " + price), e -> {
                    // checked again: someone may have bought it while this menu was open
                    if (!mm.sb.in(p) || !mm.data.contains(path)) { p.closeInventory(); msg(p, "&cThat item is gone."); return; }
                    if (!own) {
                        if (!mm.sb.shop.pay(p, price)) return;
                        mm.sb.coins(seller, price);
                        Player s = Bukkit.getPlayer(seller);
                        if (s != null) msg(s, "&aYour auction sold for " + price + " coins.");
                    }
                    mm.data.set(path, null);
                    mm.save();
                    give(p, item.clone());
                    browse(p, tab, 0, false, false);
                })
                .set(15, item(Material.RED_WOOL, "&c&lBack"), e -> browse(p, tab, 0, false, false))
                .open(p);
    }

    private void list(Player p, String text) {
        if (!mm.sb.in(p)) { msg(p, "&cGo to SkyBlock first (/sb)."); return; }
        long price = text.matches("[1-9]\\d{0,8}") ? Long.parseLong(text) : 0;
        ItemStack held = p.getInventory().getItemInMainHand();
        long mine = keys().stream().filter(k -> p.getUniqueId().toString().equals(mm.data.getString("sb.ah." + k + ".seller"))).count();
        if (price == 0 || held.getType().isAir() || mine >= MAX) { msg(p, "&cHold an item and give a price (max " + MAX + " auctions)."); return; }
        String path = "sb.ah." + UUID.randomUUID();
        mm.data.set(path + ".seller", p.getUniqueId().toString());
        mm.data.set(path + ".price", price);
        mm.data.set(path + ".item", held.clone());
        p.getInventory().setItemInMainHand(null);
        mm.save();
        msg(p, "&aListed for " + price + " coins.");
        open(p);
    }
}
