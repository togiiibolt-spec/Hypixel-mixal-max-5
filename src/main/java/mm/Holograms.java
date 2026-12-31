package mm;

import static mm.MultiMode.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;

/** Floating text made of invisible armour stands. They are never saved in the world, so none get orphaned. */
public class Holograms {
    private final MultiMode mm;
    private final Map<String, List<ArmorStand>> live = new HashMap<>();

    Holograms(MultiMode mm) {
        this.mm = mm;
        Bukkit.getScheduler().runTaskTimer(mm, this::tick, 20, 40);
    }

    private Set<String> ids() {
        var s = mm.data.getConfigurationSection("holo");
        return s == null ? new LinkedHashSet<>() : s.getKeys(false);
    }

    private void tick() {
        for (String id : ids()) {
            Location l = loc(mm.data.getString("holo." + id + ".loc"));
            if (l == null || !l.getWorld().isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)) continue;
            List<ArmorStand> stands = live.get(id);
            if (stands == null || stands.stream().anyMatch(a -> !a.isValid())) show(id, l);
        }
    }

    private void hide(String id) {
        List<ArmorStand> old = live.remove(id);
        if (old != null) old.forEach(ArmorStand::remove);
    }

    private void show(String id, Location top) {
        hide(id);
        List<ArmorStand> stands = new ArrayList<>();
        int n = 0;
        for (String line : mm.data.getStringList("holo." + id + ".lines")) {
            ArmorStand a = top.getWorld().spawn(top.clone().add(0, -0.28 * n++, 0), ArmorStand.class);
            a.setVisible(false);
            a.setMarker(true);
            a.setGravity(false);
            a.setPersistent(false);
            a.setCustomName(color(line));
            a.setCustomNameVisible(!line.isBlank());
            stands.add(a);
        }
        live.put(id, stands);
    }

    void shutdown() { new ArrayList<>(live.keySet()).forEach(this::hide); }

    /** /holo */
    void command(Player p, String[] a) {
        if (!p.hasPermission("mixalmix.admin")) { msg(p, "&cNo permission."); return; }
        String sub = a.length > 0 ? a[0].toLowerCase() : "";
        if (sub.equals("list")) { msg(p, "Holograms: " + String.join(", ", ids())); return; }
        if (a.length < 2 || !a[1].matches("[A-Za-z0-9_-]{1,24}")) {
            msg(p, "/holo create <id> <text> | addline <id> <text> | setline <id> <number> <text> | move <id> | remove <id> | list");
            return;
        }
        String id = a[1], path = "holo." + id, text = a.length > 2 ? String.join(" ", Arrays.copyOfRange(a, 2, a.length)) : "";
        if (!sub.equals("create") && !ids().contains(id)) { msg(p, "&cNo hologram with that id."); return; }
        List<String> lines = mm.data.getStringList(path + ".lines");
        switch (sub) {
            case "create" -> {
                mm.data.set(path + ".loc", loc(p.getLocation().add(0, 2, 0)));
                mm.data.set(path + ".lines", new ArrayList<>(List.of(text.isEmpty() ? "&f" + id : text)));
            }
            case "addline" -> { lines.add(text); mm.data.set(path + ".lines", lines); }
            case "setline" -> {
                String[] parts = text.split(" ", 2);
                int n = parts[0].matches("\\d{1,3}") ? Integer.parseInt(parts[0]) - 1 : -1;
                if (n < 0 || n >= lines.size() || parts.length < 2) { msg(p, "&c/holo setline <id> <number> <text>"); return; }
                lines.set(n, parts[1]);
                mm.data.set(path + ".lines", lines);
            }
            case "move" -> mm.data.set(path + ".loc", loc(p.getLocation().add(0, 2, 0)));
            case "remove" -> mm.data.set(path, null);
            default -> { msg(p, "&cUnknown action."); return; }
        }
        mm.save();
        hide(id);
        tick();
        msg(p, "&aDone.");
    }
}
