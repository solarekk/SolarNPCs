package pl.solarcode.solarnpcs;

import net.md_5.bungee.api.ChatColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SolarNPCs extends JavaPlugin implements CommandExecutor, TabCompleter, Listener {

    private final Map<String, UUID> npcs = new HashMap<>();
    private final Map<UUID, String> uuidToName = new HashMap<>();
    private final Pattern hexPattern = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private NpcGui gui;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.gui = new NpcGui(this);
        if (getCommand("solarnpc") != null) {
            getCommand("solarnpc").setExecutor(this);
            getCommand("solarnpc").setTabCompleter(this);
        }
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(gui, this);
        loadNpcs();
        startLookTask();
        getLogger().info("SolarNPCs v1.0.0 (by solarcode) zostal wlaczony!");
    }

    @Override
    public void onDisable() {
        saveConfig();
    }

    public Map<String, UUID> getNpcs() {
        return npcs;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) return true;
        if (args.length == 0) {
            sendHelp(player);
            return true;
        }
        String action = args[0].toLowerCase();
        if (action.equals("panel") || action.equals("gui")) {
            gui.openMainPanel(player);
            return true;
        }
        if (action.equals("list")) {
            player.sendMessage(color("&6&lNPC (" + npcs.size() + "): &e" + String.join(", ", npcs.keySet())));
            return true;
        }
        if (args.length < 2) {
            sendHelp(player);
            return true;
        }
        String name = args[1].toLowerCase();
        switch (action) {
            case "create" -> {
                if (npcs.containsKey(name)) {
                    player.sendMessage(color("&cNPC o takiej nazwie juz istnieje!"));
                    return true;
                }
                EntityType type = EntityType.VILLAGER;
                if (args.length >= 3) {
                    try {
                        type = EntityType.valueOf(args[2].toUpperCase());
                    } catch (IllegalArgumentException e) {
                        player.sendMessage(color("&cNieznany typ bytu! Uzyto VILLAGER."));
                    }
                }
                createNpc(name, player.getLocation(), type);
                player.sendMessage(color("&aUtworzono NPC &e" + name + " &7(" + type.name() + ")&a!"));
            }
            case "linkholo" -> {
                if (!npcs.containsKey(name) || args.length < 3) {
                    player.sendMessage(color("&cUzycie: /snpc linkholo <npc> <hologram>"));
                    return true;
                }
                String holoName = args[2].toLowerCase();
                if (linkHolo(name, holoName)) {
                    player.sendMessage(color("&aPolaczono NPC &e" + name + " &az hologramem &b" + holoName + "&a!"));
                } else {
                    player.sendMessage(color("&cNie znaleziono hologramu lub brak pluginu SolarHolograms!"));
                }
            }
            case "unlinkholo" -> {
                if (!npcs.containsKey(name)) return true;
                getConfig().set("npcs." + name + ".linked_holo", null);
                saveConfig();
                player.sendMessage(color("&eOdlaczono hologram od NPC &6" + name + "&e!"));
            }
            case "holoheight" -> {
                if (!npcs.containsKey(name) || args.length < 3) {
                    player.sendMessage(color("&cUzycie: /snpc holoheight <npc> <wysokosc np. 2.3>"));
                    return true;
                }
                try {
                    double h = Double.parseDouble(args[2]);
                    getConfig().set("npcs." + name + ".holo_offset", h);
                    saveConfig();
                    syncLinkedHolo(name);
                    player.sendMessage(color("&aUstawiono wysokosc hologramu na &b" + h + "&a!"));
                } catch (NumberFormatException e) {
                    player.sendMessage(color("&cPodaj poprawna liczbe!"));
                }
            }
            case "cmd" -> {
                if (!npcs.containsKey(name) || args.length < 3) {
                    player.sendMessage(color("&cUzycie: /snpc cmd <npc> <komenda bez />"));
                    return true;
                }
                String cmd = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
                getConfig().set("npcs." + name + ".command", cmd);
                saveConfig();
                player.sendMessage(color("&aUstawiono komende dla &e" + name + "&a: &f/" + cmd));
            }
            case "movehere" -> {
                if (npcs.containsKey(name)) {
                    moveHere(name, player.getLocation());
                    player.sendMessage(color("&aPrzeniesiono NPC &e" + name + "&a!"));
                }
            }
            case "tp" -> {
                Entity e = Bukkit.getEntity(npcs.get(name));
                if (e != null) player.teleport(e.getLocation());
            }
            case "delete" -> {
                if (npcs.containsKey(name)) {
                    deleteNpc(name);
                    player.sendMessage(color("&cUsunieto NPC &e" + name + "&c!"));
                }
            }
            default -> sendHelp(player);
        }
        return true;
    }

    public void createNpc(String name, Location loc, EntityType type) {
        Entity entity = loc.getWorld().spawnEntity(loc, type);
        entity.setInvulnerable(true);
        entity.setSilent(true);
        entity.setCustomNameVisible(false);
        if (entity instanceof LivingEntity le) {
            le.setAI(false);
            le.setRemoveWhenFarAway(false);
            le.setCollidable(false);
        }
        npcs.put(name, entity.getUniqueId());
        uuidToName.put(entity.getUniqueId(), name);
        getConfig().set("npcs." + name + ".uuid", entity.getUniqueId().toString());
        getConfig().set("npcs." + name + ".type", type.name());
        getConfig().set("npcs." + name + ".location", loc);
        getConfig().set("npcs." + name + ".look", true);
        getConfig().set("npcs." + name + ".holo_offset", 2.3);
        saveConfig();
    }

    public boolean linkHolo(String npcName, String holoName) {
        Plugin sh = Bukkit.getPluginManager().getPlugin("SolarHolograms");
        if (sh == null || !sh.isEnabled()) return false;
        String uuidStr = sh.getConfig().getString("holograms." + holoName + ".uuid");
        if (uuidStr == null) return false;

        getConfig().set("npcs." + npcName + ".linked_holo", holoName);
        saveConfig();
        syncLinkedHolo(npcName);
        return true;
    }

    public void syncLinkedHolo(String npcName) {
        String holoName = getConfig().getString("npcs." + npcName + ".linked_holo");
        if (holoName == null) return;

        Plugin sh = Bukkit.getPluginManager().getPlugin("SolarHolograms");
        if (sh == null || !sh.isEnabled()) return;

        Entity npc = Bukkit.getEntity(npcs.get(npcName));
        if (npc == null) return;

        String holoUuidStr = sh.getConfig().getString("holograms." + holoName + ".uuid");
        if (holoUuidStr == null) return;

        Entity holo = Bukkit.getEntity(UUID.fromString(holoUuidStr));
        double offset = getConfig().getDouble("npcs." + npcName + ".holo_offset", 2.3);
        Location targetLoc = npc.getLocation().clone().add(0, offset, 0);

        if (holo != null) {
            holo.teleport(targetLoc);
            sh.getConfig().set("holograms." + holoName + ".location", targetLoc);
            sh.saveConfig();
        }
    }

    public void moveHere(String name, Location loc) {
        Entity e = Bukkit.getEntity(npcs.get(name));
        if (e != null) {
            e.teleport(loc);
            getConfig().set("npcs." + name + ".location", loc);
            saveConfig();
            syncLinkedHolo(name);
        }
    }

    public void deleteNpc(String name) {
        UUID uuid = npcs.remove(name);
        if (uuid != null) {
            uuidToName.remove(uuid);
            Entity e = Bukkit.getEntity(uuid);
            if (e != null) e.remove();
        }
        getConfig().set("npcs." + name, null);
        saveConfig();
    }

    private void loadNpcs() {
        ConfigurationSection sec = getConfig().getConfigurationSection("npcs");
        if (sec == null) return;
        for (String name : sec.getKeys(false)) {
            String uuidStr = sec.getString(name + ".uuid");
            Location loc = sec.getLocation(name + ".location");
            String typeStr = sec.getString(name + ".type", "VILLAGER");
            if (uuidStr != null && loc != null) {
                Entity en = Bukkit.getEntity(UUID.fromString(uuidStr));
                if (en == null) {
                    en = loc.getWorld().spawnEntity(loc, EntityType.valueOf(typeStr));
                    getConfig().set("npcs." + name + ".uuid", en.getUniqueId().toString());
                }
                en.setInvulnerable(true);
                en.setSilent(true);
                en.setCustomNameVisible(false);
                if (en instanceof LivingEntity le) {
                    le.setAI(false);
                    le.setRemoveWhenFarAway(false);
                    le.setCollidable(false);
                }
                npcs.put(name, en.getUniqueId());
                uuidToName.put(en.getUniqueId(), name);
                syncLinkedHolo(name);
            }
        }
        saveConfig();
    }

    private void startLookTask() {
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Map.Entry<String, UUID> entry : npcs.entrySet()) {
                String name = entry.getKey();
                if (!getConfig().getBoolean("npcs." + name + ".look", true)) continue;
                Entity npc = Bukkit.getEntity(entry.getValue());
                if (npc == null) continue;

                Player nearest = null;
                double minDist = 36.0;
                for (Player p : npc.getWorld().getPlayers()) {
                    double d = p.getLocation().distanceSquared(npc.getLocation());
                    if (d < minDist) {
                        minDist = d;
                        nearest = p;
                    }
                }
                if (nearest != null) {
                    Location npcLoc = npc.getLocation();
                    Location pLoc = nearest.getEyeLocation();
                    double dx = pLoc.getX() - npcLoc.getX();
                    double dy = pLoc.getY() - (npcLoc.getY() + 1.5);
                    double dz = pLoc.getZ() - npcLoc.getZ();
                    double distXZ = Math.sqrt(dx * dx + dz * dz);
                    float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                    float pitch = (float) Math.toDegrees(-Math.atan2(dy, distXZ));
                    npc.setRotation(yaw, pitch);
                }
            }
        }, 20L, 4L);
    }

    @EventHandler
    public void onInteract(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        String name = uuidToName.get(e.getRightClicked().getUniqueId());
        if (name == null) return;
        e.setCancelled(true);

        Player p = e.getPlayer();
        if (p.isSneaking() && p.hasPermission("solarnpcs.admin")) {
            gui.openEditPanel(p, name);
            return;
        }
        String cmd = getConfig().getString("npcs." + name + ".command");
        if (cmd != null && !cmd.isEmpty()) {
            p.performCommand(cmd.replace("%player%", p.getName()));
        }
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (uuidToName.containsKey(e.getEntity().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    public List<String> getAvailableHolos() {
        Plugin sh = Bukkit.getPluginManager().getPlugin("SolarHolograms");
        if (sh == null || !sh.isEnabled()) return Collections.emptyList();
        ConfigurationSection sec = sh.getConfig().getConfigurationSection("holograms");
        if (sec == null) return Collections.emptyList();
        return new ArrayList<>(sec.getKeys(false));
    }

    public String color(String text) {
        Matcher m = hexPattern.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) m.appendReplacement(sb, ChatColor.of("#" + m.group(1)).toString());
        m.appendTail(sb);
        return ChatColor.translateAlternateColorCodes('&', sb.toString());
    }

    private void sendHelp(Player p) {
        p.sendMessage(color("&6&lSolarNPCs v1.0 &7by &esolarcode"));
        p.sendMessage(color("&a/snpc panel &7- Otwiera panel GUI (lub Shift + PPM na NPC)"));
        p.sendMessage(color("&e/snpc create <nazwa> [typ] &7- Tworzy NPC"));
        p.sendMessage(color("&e/snpc linkholo <npc> <hologram> &7- Laczy hologram z NPC"));
        p.sendMessage(color("&e/snpc unlinkholo <npc> &7- Odlacza hologram"));
        p.sendMessage(color("&e/snpc holoheight <npc> <wysokosc> &7- Wysokosc hologramu"));
        p.sendMessage(color("&e/snpc cmd <npc> <komenda> &7- Komenda po kliknieciu"));
        p.sendMessage(color("&e/snpc movehere <nazwa> &7| &e/snpc tp <nazwa> &7| &e/snpc delete <nazwa>"));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String a, String[] args) {
        if (args.length == 1) {
            return List.of("panel", "create", "linkholo", "unlinkholo", "holoheight", "cmd", "movehere", "tp", "list", "delete")
                    .stream().filter(x -> x.startsWith(args[0].toLowerCase())).toList();
        }
        if (args.length == 2 && !List.of("panel", "list", "create").contains(args[0].toLowerCase())) {
            return npcs.keySet().stream().filter(x -> x.startsWith(args[1].toLowerCase())).toList();
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("create")) {
            return List.of("VILLAGER", "ZOMBIE", "SKELETON", "IRON_GOLEM", "ALLAY", "WITCH", "PILLAGER", "PIGLIN")
                    .stream().filter(x -> x.startsWith(args[2].toUpperCase())).toList();
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("linkholo")) {
            return getAvailableHolos().stream().filter(x -> x.startsWith(args[2].toLowerCase())).toList();
        }
        return Collections.emptyList();
    }
}
