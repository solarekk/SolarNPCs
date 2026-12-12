package pl.solarcode.solarnpcs;

import net.md_5.bungee.api.ChatColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

public class NpcGui implements Listener {

    private final SolarNPCs plugin;
    private final Map<UUID, String> cmdSession = new HashMap<>();
    private final String MAIN_TITLE;
    private final String EDIT_PREFIX;
    private final String LINK_PREFIX;

    public NpcGui(SolarNPCs plugin) {
        this.plugin = plugin;
        this.MAIN_TITLE = plugin.color("&8» &6&lSolarNPCs &7Panel");
        this.EDIT_PREFIX = plugin.color("&8» &eNPC: &f");
        this.LINK_PREFIX = plugin.color("&8» &bWybierz Holo: &f");
    }

    public void openMainPanel(Player player) {
        Inventory inv = Bukkit.createInventory(null, 54, MAIN_TITLE);
        ItemStack pane = item(Material.GRAY_STAINED_GLASS_PANE, " ", null);
        for (int i = 45; i < 54; i++) inv.setItem(i, pane);
        inv.setItem(49, item(Material.EMERALD_BLOCK, "&a&l+ Nowy NPC", List.of("&7Uzyj: &e/snpc create <nazwa> [typ]")));

        int slot = 0;
        for (String name : plugin.getNpcs().keySet()) {
            if (slot >= 45) break;
            String type = plugin.getConfig().getString("npcs." + name + ".type", "VILLAGER");
            String holo = plugin.getConfig().getString("npcs." + name + ".linked_holo", "Brak");
            String cmd = plugin.getConfig().getString("npcs." + name + ".command", "Brak");

            inv.setItem(slot++, item(Material.PLAYER_HEAD, "&6&l" + name, List.of(
                    "&7Typ: &e" + type,
                    "&7Polaczony Hologram: &b" + holo,
                    "&7Komenda: &f/" + cmd,
                    "&aKliknij, aby edytowac!"
            )));
        }
        player.openInventory(inv);
    }

    public void openEditPanel(Player player, String name) {
        if (!plugin.getNpcs().containsKey(name)) {
            openMainPanel(player);
            return;
        }
        Inventory inv = Bukkit.createInventory(null, 36, EDIT_PREFIX + name);
        ItemStack bg = item(Material.BLACK_STAINED_GLASS_PANE, " ", null);
        for (int i = 0; i < 36; i++) inv.setItem(i, bg);

        String holo = plugin.getConfig().getString("npcs." + name + ".linked_holo", "Brak");
        double offset = plugin.getConfig().getDouble("npcs." + name + ".holo_offset", 2.3);
        boolean look = plugin.getConfig().getBoolean("npcs." + name + ".look", true);
        String cmd = plugin.getConfig().getString("npcs." + name + ".command", "Brak");

        inv.setItem(10, item(Material.ENDER_PEARL, "&b&lPrzenies NPC tutaj", List.of("&7Przenosi NPC wraz z hologramem")));
        inv.setItem(11, item(Material.COMPASS, "&a&lTeleportuj do NPC", List.of("&7Przenosi Cie do NPC")));
        inv.setItem(12, item(Material.NAME_TAG, "&3&lPolacz z SolarHolograms", List.of(
                "&7Aktualny hologram: &b" + holo,
                "&aLPM: Wybierz hologram z listy",
                "&cPPM: Odlacz hologram"
        )));
        inv.setItem(13, item(Material.FEATHER, "&d&lWysokosc Hologramu: &f" + offset, List.of("&aLPM: +0.1 (wyzej)", "&cPPM: -0.1 (nizej)")));
        inv.setItem(14, item(Material.COMMAND_BLOCK, "&e&lKomenda po kliknieciu", List.of("&7Aktualna: &f/" + cmd, "&aKliknij, aby wpisac na czacie")));
        inv.setItem(15, item(Material.ENDER_EYE, "&6&lPatrzenie na gracza: " + (look ? "&aTAK" : "&cNIE"), List.of("&7Przelacz obracanie glowy NPC")));

        inv.setItem(27, item(Material.ARROW, "&c« Powrot", null));
        inv.setItem(35, item(Material.BARRIER, "&4&lUSUN NPC", List.of("&cTrwale usuwa tego NPC")));
        player.openInventory(inv);
    }

    public void openHoloSelectPanel(Player player, String npcName) {
        Inventory inv = Bukkit.createInventory(null, 36, LINK_PREFIX + npcName);
        List<String> holos = plugin.getAvailableHolos();
        if (holos.isEmpty()) {
            inv.setItem(13, item(Material.REDSTONE_BLOCK, "&cBrak hologramow", List.of("&7Stworz hologram w SolarHolograms", "&7uzywajac /sh create <nazwa> <tekst>")));
        } else {
            int slot = 0;
            for (String h : holos) {
                if (slot >= 27) break;
                inv.setItem(slot++, item(Material.BEACON, "&b&l" + h, List.of("&7Kliknij, aby polaczyc ten", "&7hologram z NPC &e" + npcName)));
            }
        }
        inv.setItem(31, item(Material.ARROW, "&c« Anuluj", null));
        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        String title = e.getView().getTitle();

        if (title.equals(MAIN_TITLE)) {
            e.setCancelled(true);
            ItemStack it = e.getCurrentItem();
            if (it == null || !it.hasItemMeta()) return;
            if (it.getType() == Material.EMERALD_BLOCK) {
                p.closeInventory();
                p.sendMessage(plugin.color("&eWpisz: &a/snpc create <nazwa> [typ]"));
            } else if (it.getType() == Material.PLAYER_HEAD) {
                openEditPanel(p, ChatColor.stripColor(it.getItemMeta().getDisplayName()));
            }
        } else if (title.startsWith(EDIT_PREFIX)) {
            e.setCancelled(true);
            String name = ChatColor.stripColor(title.substring(EDIT_PREFIX.length()));
            ItemStack it = e.getCurrentItem();
            if (it == null || !it.hasItemMeta()) return;

            switch (it.getType()) {
                case ENDER_PEARL -> {
                    plugin.moveHere(name, p.getLocation());
                    openEditPanel(p, name);
                }
                case COMPASS -> {
                    Entity en = Bukkit.getEntity(plugin.getNpcs().get(name));
                    if (en != null) {
                        p.closeInventory();
                        p.teleport(en.getLocation());
                    }
                }
                case NAME_TAG -> {
                    if (e.isRightClick()) {
                        plugin.getConfig().set("npcs." + name + ".linked_holo", null);
                        plugin.saveConfig();
                        openEditPanel(p, name);
                    } else {
                        openHoloSelectPanel(p, name);
                    }
                }
                case FEATHER -> {
                    double cur = plugin.getConfig().getDouble("npcs." + name + ".holo_offset", 2.3);
                    double next = Math.round((e.isLeftClick() ? cur + 0.1 : cur - 0.1) * 10.0) / 10.0;
                    plugin.getConfig().set("npcs." + name + ".holo_offset", next);
                    plugin.saveConfig();
                    plugin.syncLinkedHolo(name);
                    openEditPanel(p, name);
                }
                case COMMAND_BLOCK -> {
                    p.closeInventory();
                    cmdSession.put(p.getUniqueId(), name);
                    p.sendMessage(plugin.color("&eWpisz komende (bez /) na czacie (lub &canuluj&e):"));
                }
                case ENDER_EYE -> {
                    boolean look = !plugin.getConfig().getBoolean("npcs." + name + ".look", true);
                    plugin.getConfig().set("npcs." + name + ".look", look);
                    plugin.saveConfig();
                    openEditPanel(p, name);
                }
                case ARROW -> openMainPanel(p);
                case BARRIER -> {
                    plugin.deleteNpc(name);
                    openMainPanel(p);
                }
                default -> {}
            }
        } else if (title.startsWith(LINK_PREFIX)) {
            e.setCancelled(true);
            String npcName = ChatColor.stripColor(title.substring(LINK_PREFIX.length()));
            ItemStack it = e.getCurrentItem();
            if (it == null || !it.hasItemMeta()) return;

            if (it.getType() == Material.ARROW) {
                openEditPanel(p, npcName);
            } else if (it.getType() == Material.BEACON) {
                String holoName = ChatColor.stripColor(it.getItemMeta().getDisplayName());
                plugin.linkHolo(npcName, holoName);
                p.sendMessage(plugin.color("&aPolaczono NPC &e" + npcName + " &az hologramem &b" + holoName + "&a!"));
                openEditPanel(p, npcName);
            }
        }
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent e) {
        Player p = e.getPlayer();
        if (!cmdSession.containsKey(p.getUniqueId())) return;
        e.setCancelled(true);
        String name = cmdSession.remove(p.getUniqueId());
        String msg = e.getMessage();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!msg.equalsIgnoreCase("anuluj") && plugin.getNpcs().containsKey(name)) {
                plugin.getConfig().set("npcs." + name + ".command", msg.startsWith("/") ? msg.substring(1) : msg);
                plugin.saveConfig();
            }
            openEditPanel(p, name);
        });
    }

    private ItemStack item(Material mat, String name, List<String> lore) {
        ItemStack it = new ItemStack(mat);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(plugin.color(name));
            if (lore != null) meta.setLore(lore.stream().map(plugin::color).toList());
            it.setItemMeta(meta);
        }
        return it;
    }
}
