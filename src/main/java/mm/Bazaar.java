package mm;

import static mm.MultiMode.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** SkyBlock bazaar: category tabs on the left, goods in the middle, actions along the bottom. */
public class Bazaar {
    private enum Cat {
        FARMING("&e", Material.GOLDEN_HOE, Material.YELLOW_STAINED_GLASS_PANE,
                "WHEAT:4,CARROT:3,POTATO:3,SUGAR_CANE:4,PUMPKIN:8,MELON_SLICE:2,APPLE:5,FEATHER:4,LEATHER:7,PORKCHOP:6"),
        MINING("&b", Material.DIAMOND_PICKAXE, Material.LIGHT_BLUE_STAINED_GLASS_PANE,
                "COBBLESTONE:2,COAL:6,RAW_IRON:14,RAW_GOLD:20,LAPIS_LAZULI:5,REDSTONE:5,DIAMOND:90,EMERALD:60,OBSIDIAN:40,QUARTZ:12,GRAVEL:2,SAND:2"),
        COMBAT("&c", Material.IRON_SWORD, Material.RED_STAINED_GLASS_PANE,
                "ROTTEN_FLESH:4,BONE:6,STRING:6,GUNPOWDER:9,ENDER_PEARL:30,GHAST_TEAR:70,SLIME_BALL:12,MAGMA_CREAM:18,BLAZE_ROD:35,SPIDER_EYE:8"),
        FORAGING("&6", Material.FISHING_ROD, Material.ORANGE_STAINED_GLASS_PANE,
                "OAK_LOG:4,SPRUCE_LOG:4,BIRCH_LOG:4,JUNGLE_LOG:5,ACACIA_LOG:5,DARK_OAK_LOG:5"),
        ODDITIES("&d", Material.ENCHANTING_TABLE, Material.PINK_STAINED_GLASS_PANE,
                "INK_SAC:5,COD:6,SALMON:8,CLAY_BALL:3,NETHER_WART:10,GLOWSTONE_DUST:9");

        final String color; final Material icon, pane; final Map<Material, Double> goods = new LinkedHashMap<>();
        Cat(String color, Material icon, Material pane, String list) {
            this.color = color; this.icon = icon; this.pane = pane;
            for (String s : list.split(",")) goods.put(Material.valueOf(s.split(":")[0]), Double.parseDouble(s.split(":")[1]));
        }
        String label() { return name().charAt(0) + name().substring(1).toLowerCase(); }
    }

    private static final int[] GRID = {2, 3, 4, 5, 6, 7, 11, 12, 13, 14, 15, 16, 20, 21, 22, 23, 24, 25, 29, 30, 31, 32, 33, 34};
    private final MultiMode mm;

    Bazaar(MultiMode mm) { this.mm = mm; }

    private static double base(Material m) {
        for (Cat c : Cat.values()) if (c.goods.containsKey(m)) return c.goods.get(m);
        throw new IllegalArgumentException(m.name());
    }

    private double price(Material m) { return mm.data.getDouble("sb.bz." + m.name(), base(m)); }

    /** Prices slowly return to normal. */
    void drift() {
        for (Cat c : Cat.values())
            c.goods.forEach((m, b) -> mm.data.set("sb.bz." + m.name(), price(m) + (b - price(m)) * 0.01));
        mm.later();
    }

    void open(Player p) { open(p, Cat.FARMING); }

    private void open(Player p, Cat cat) {
        if (!mm.sb.in(p)) { msg(p, "&cGo to SkyBlock first (/sb)."); return; }
        Menu m = new Menu("Bazaar \u279c " + cat.label(), 6).theme(cat.pane);
        frame(m, p, cat);
        int n = 0;
        for (Material type : cat.goods.keySet()) {
            double price = price(type);
            m.set(GRID[n++], item(type, cat.color + "&l" + pretty(type).toUpperCase(), "&7Buy price: &6" + String.format("%.1f", price * 1.1),
                    "&7Sell price: &6" + String.format("%.1f", price * 0.9), "", "&eClick to trade"), e -> product(p, cat, type));
        }
        m.open(p);
    }

    private void frame(Menu m, Player p, Cat open) {
        ItemStack edge = item(open.pane, " ");
        for (int slot : new int[]{1, 8, 10, 17, 19, 26, 28, 35, 37, 44, 46, 53}) m.set(slot, edge, null);
        int row = 0;
        for (Cat c : Cat.values())
            m.set(row++ * 9, item(c.icon, c.color + "&l" + c.label(), c == open ? "&aViewing" : "&eClick to view"), e -> open(p, c));
        m.set(45, item(Material.OAK_SIGN, "&a&lSearch", "&7Type an item name"), e -> mm.ask(p, "Search for what?", text -> {
            String want = text.toUpperCase().replace(' ', '_');
            for (Cat c : Cat.values())
                for (Material type : c.goods.keySet())
                    if (type.name().contains(want)) { product(p, c, type); return; }
            msg(p, "&cNothing found.");
            open(p, open);
        }));
        m.set(47, item(Material.CHEST, "&a&lSell Inventory", "&7Sells every bazaar item you carry"), e -> { sellAll(p); open(p, open); });
        m.set(49, item(Material.BARRIER, "&c&lClose"), e -> p.closeInventory());
        m.set(50, item(Material.BOOK, "&6&lYour Purse", "&7Coins: &6" + mm.sb.coins(p.getUniqueId())), null);
    }

    private void product(Player p, Cat cat, Material type) {
        if (!mm.sb.in(p)) return;
        double price = price(type);
        Menu m = new Menu("Bazaar \u279c " + pretty(type), 4).theme(cat.pane);
        m.set(4, item(type, cat.color + "&l" + pretty(type).toUpperCase(), "&7You have: &f" + count(p, type),
                "&7Coins: &6" + mm.sb.coins(p.getUniqueId())), null);
        int[] amounts = {1, 64, 1, 2304};
        String[] labels = {"&a&lBuy 1", "&a&lBuy 64", "&c&lSell 1", "&c&lSell All"};
        Material[] icons = {Material.LIME_DYE, Material.EMERALD_BLOCK, Material.ORANGE_DYE, Material.GOLD_BLOCK};
        for (int i = 0; i < 4; i++) {
            int amount = amounts[i];
            boolean buy = i < 2;
            m.set(new int[]{11, 12, 14, 15}[i], item(icons[i], labels[i], "&7About &6" + String.format("%.1f", price * (buy ? 1.1 : 0.9)) + " &7each"),
                    e -> { trade(p, type, amount, buy); product(p, cat, type); });
        }
        m.set(31, item(Material.ARROW, "&7Back"), e -> open(p, cat));
        m.open(p);
    }

    private int count(Player p, Material type) {
        int n = 0;
        for (ItemStack i : p.getInventory().getStorageContents()) if (i != null && i.getType() == type && !i.hasItemMeta()) n += i.getAmount();
        return n;
    }

    private void sellAll(Player p) {
        for (Cat c : Cat.values())
            for (Material type : c.goods.keySet()) if (count(p, type) > 0) trade(p, type, 2304, false);
    }

    /** Price moves one step per item, so buying and selling straight back always loses money. */
    private void trade(Player p, Material type, int amount, boolean buy) {
        if (!mm.sb.in(p)) return;
        double price = price(type), base = base(type), total = 0;
        if (!buy) {
            amount = Math.min(amount, count(p, type));
            if (amount == 0) { msg(p, "&cYou have none to sell."); return; }
        }
        for (int n = 0; n < amount; n++) {
            if (buy) { total += price * 1.1; price = Math.min(base * 2, price * 1.001); }
            else { price = Math.max(base * 0.5, price / 1.001); total += price * 0.9; }
        }
        long coins = buy ? (long) Math.ceil(total) : (long) Math.floor(total);
        if (buy) {
            if (!mm.sb.shop.pay(p, coins)) return;
            give(p, new ItemStack(type, amount));
        } else {
            int left = amount;
            ItemStack[] items = p.getInventory().getStorageContents();
            for (int i = 0; i < items.length && left > 0; i++) {
                if (items[i] == null || items[i].getType() != type || items[i].hasItemMeta()) continue;
                int take = Math.min(left, items[i].getAmount());
                left -= take;
                items[i].setAmount(items[i].getAmount() - take);
            }
            p.getInventory().setStorageContents(items);
            mm.sb.coins(p.getUniqueId(), coins);
        }
        mm.data.set("sb.bz." + type.name(), price);
        mm.later();
        msg(p, (buy ? "&aBought " : "&aSold ") + amount + " " + pretty(type) + " for " + coins + " coins.");
    }
}
