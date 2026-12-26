package aetherium;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

/**
 * Monolitos oficiales del lobby. Son puntos de viaje locales al mismo mundo;
 * no sustituyen los Portales de Mundos ni las futuras estructuras personales.
 */
public final class MonolithManager implements Listener {
    private static final String ROOT = "monolitos";
    private static final String PREFIX = "§6[AETHERIUM] §f";
    private static final List<String> AFFINITIES = Arrays.asList("celestial", "draconica", "abismal", "natural", "ancestral");
    private static final List<String> CATEGORIES = Arrays.asList("Lobby", "Mundos", "Mazmorras", "Eventos", "Zonas especiales");
    private final AetheriumNucleoDelLegado plugin;
    private final Map<UUID, Set<String>> inRange15 = new HashMap<>();
    private final Map<UUID, Set<String>> inRange10 = new HashMap<>();
    private final Map<UUID, Long> lastTravel = new HashMap<>();
    private final Map<UUID, Long> lastCombat = new HashMap<>();
    private final Map<UUID, Long> lastLift = new HashMap<>();
    private final Map<UUID, Long> travelStarted = new HashMap<>();
    private final Set<UUID> activeTravels = new HashSet<>();
    private final Set<UUID> activeLifts = new HashSet<>();
    private final NamespacedKey actionKey;
    private final NamespacedKey idKey;

    MonolithManager(AetheriumNucleoDelLegado plugin) {
        this.plugin = plugin;
        this.actionKey = new NamespacedKey(plugin, "monolith_action");
        this.idKey = new NamespacedKey(plugin, "monolith_id");
    }

    void start() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::ambientEffects, 20L, 20L);
    }

    void shutdown() {
        activeTravels.clear();
        activeLifts.clear();
        travelStarted.clear();
        inRange15.clear();
        inRange10.clear();
        lastLift.clear();
    }

    private String path(String id) { return ROOT + "." + id; }
    private boolean exists(String id) { return plugin.getConfig().isConfigurationSection(path(id)); }
    private String clean(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "_"); }
    private Location core(String id) {
        String p = path(id);
        World w = Bukkit.getWorld(plugin.getConfig().getString(p + ".world", ""));
        if (w == null) return null;
        return new Location(w, plugin.getConfig().getDouble(p + ".x"), plugin.getConfig().getDouble(p + ".y"), plugin.getConfig().getDouble(p + ".z"));
    }
    private String name(String id) { return plugin.getConfig().getString(path(id) + ".nombre", id); }
    private String affinity(String id) { return plugin.getConfig().getString(path(id) + ".afinidad", "ancestral"); }
    private boolean admin(Player p) { return p.hasPermission("aetherium.legado.admin"); }
    private void msg(CommandSender s, String m) { s.sendMessage(PREFIX + m); }
    private void audit(CommandSender actor, String action) {
        String who = actor instanceof Player ? ((Player) actor).getUniqueId().toString() : "CONSOLE";
        List<String> log = plugin.getConfig().getStringList("auditoria_monolitos");
        log.add(System.currentTimeMillis() + "|" + who + "|" + action);
        while (log.size() > 500) log.remove(0);
        plugin.getConfig().set("auditoria_monolitos", log);
        plugin.saveConfig();
    }

    boolean handleCommand(CommandSender sender, String[] args) {
        if (args.length < 2 || args[1].equalsIgnoreCase("ayuda")) {
            msg(sender, "§e/legado monolito crear <id> <afinidad> <nombre>");
            msg(sender, "§e/legado monolito eliminar <id> (alias: borrar) | lista | info <id>");
            msg(sender, "§e/legado monolito estado <id> activar|desactivar | reubicar <id> | nombre <id> <nombre>");
            msg(sender, "§e/legado monolito destino <id> agregar <destino> <categoria> <nombre>");
            msg(sender, "§e/legado monolito destino <id> borrar|activar|desactivar <destino>");
            msg(sender, "§e/legado monolito coords <id> <destino> | afinidad <id> <tipo> | mensaje <id> <texto>");
            msg(sender, "§e/legado monolito radio <id> <bloques> | elevacion <id> <si/no> [altura]");
            msg(sender, "§e/legado monolito cooldown <id> <segundos> | combate <id> <segundos>");
            msg(sender, "§e/legado monolito requisito <id> <destino> <permiso|ninguno>");
            msg(sender, "§e/legado monolito peligro <id> <destino> <si/no> | mantenimiento <id> <destino|off>");
            msg(sender, "§e/legado monolito destinos <id> | verificar <id> | stats <id>");
            msg(sender, "§e/legado monolito coords <id> <destino> | descripcion <id> <destino> <texto>");
            msg(sender, "§e/legado monolito icono <id> <destino> <MATERIAL> | requisito <id> <destino> <permiso|ninguno>");
            msg(sender, "§e/legado monolito peligro <id> <destino> <si|no> | mantenimiento <id> <destino|off>");
            msg(sender, "§e/legado monolito radio <id> <bloques> | elevacion <id> <si|no> [altura]");
            msg(sender, "§e/legado monolito cooldown <id> <segundos> | combate <id> <segundos>");
            return true;
        }
        String op = args[1].toLowerCase(Locale.ROOT);
        if (op.equals("lista")) {
            ConfigurationSection all = plugin.getConfig().getConfigurationSection(ROOT);
            msg(sender, "§eMonolitos registrados: §f" + (all == null ? "ninguno" : String.join(", ", all.getKeys(false))));
            return true;
        }
        if (!(sender instanceof Player) || !admin((Player) sender)) {
            msg(sender, "§cEsta operación requiere un jugador administrador.");
            return true;
        }
        Player p = (Player) sender;
        if (op.equals("info") && args.length >= 3) {
            String id = clean(args[2]);
            if (!exists(id)) { msg(sender, "§cNo existe ese monolito."); return true; }
            String base = path(id);
            ConfigurationSection destinations = plugin.getConfig().getConfigurationSection(base + ".destinos");
            Location at = core(id);
            msg(sender, "§6Monolito: §f" + name(id) + " §7(" + id + ")");
            msg(sender, "§7Afinidad: §f" + affinity(id) + " §7| Estado: "
                    + (plugin.getConfig().getBoolean(base + ".activo", true) ? "§aActivo" : "§cDesactivado"));
            msg(sender, "§7Ubicación: §f" + (at == null ? "mundo no cargado" : at.getWorld().getName()
                    + " " + at.getBlockX() + " " + at.getBlockY() + " " + at.getBlockZ()));
            msg(sender, "§7Destinos: §f" + (destinations == null ? 0 : destinations.getKeys(false).size())
                    + " §7| Viajes: §f" + plugin.getConfig().getInt(base + ".stats.viajes"));
            msg(sender, "§7Radio: §f" + plugin.getConfig().getInt(base + ".radio_mensaje", 15)
                    + " §7| Elevación: §f" + (plugin.getConfig().getBoolean(base + ".elevacion_habilitada", true) ? "sí" : "no")
                    + " §7(" + plugin.getConfig().getInt(base + ".elevacion_altura", 25) + " bloques)");
            return true;
        }
        if (op.equals("destinos") && args.length >= 3) {
            String id = clean(args[2]);
            if (!exists(id)) { msg(sender, "§cNo existe ese monolito."); return true; }
            ConfigurationSection destinations = plugin.getConfig().getConfigurationSection(path(id) + ".destinos");
            if (destinations == null || destinations.getKeys(false).isEmpty()) { msg(sender, "§eEste monolito todavía no tiene destinos."); return true; }
            msg(sender, "§6Destinos de §f" + name(id) + "§6:");
            for (String dest : destinations.getKeys(false)) {
                String dp = path(id) + ".destinos." + dest;
                msg(sender, "§7- §f" + dest + " §8| " + plugin.getConfig().getString(dp + ".categoria", "Sin categoría")
                        + " §8| " + (plugin.getConfig().getBoolean(dp + ".activo", true) ? "§aActivo" : "§cCerrado"));
            }
            return true;
        }

        if (op.equals("verificar") && args.length >= 3) {
            String id = clean(args[2]);
            if (!exists(id)) { msg(sender, "§cNo existe ese monolito."); return true; }
            Location monolithCore = core(id);
            if (monolithCore == null) { msg(sender, "§cNo se puede verificar: el mundo del monolito no está cargado o no existe."); return true; }
            ConfigurationSection destinations = plugin.getConfig().getConfigurationSection(path(id) + ".destinos");
            if (destinations == null || destinations.getKeys(false).isEmpty()) {
                msg(sender, "§eMonolito válido, pero todavía no tiene destinos.");
                return true;
            }
            int valid = 0, invalid = 0;
            msg(sender, "§6Verificación de §f" + name(id) + "§6:");
            for (String dest : destinations.getKeys(false)) {
                String dp = path(id) + ".destinos." + dest;
                Location target = readLocation(dp);
                String issue = null;
                if (target == null) issue = "mundo del destino no cargado";
                else if (!target.getWorld().equals(monolithCore.getWorld())) issue = "está en otro mundo";
                else if (!safeLanding(target)) issue = "aterrizaje inseguro o fuera del borde del mundo";
                if (issue == null) {
                    valid++;
                    msg(sender, "§a✓ §f" + dest + " §7— ubicación segura");
                } else {
                    invalid++;
                    msg(sender, "§c✗ §f" + dest + " §7— " + issue);
                }
            }
            msg(sender, "§eResultado: §a" + valid + " válidos §7/ §c" + invalid + " con problemas§e.");
            return true;
        }
        if (op.equals("crear") && args.length >= 5) {
            String id = clean(args[2]), a = args[3].toLowerCase(Locale.ROOT);
            if (id.isEmpty() || id.length() > 32) { msg(sender, "§cEl ID debe tener entre 1 y 32 caracteres: letras, números, guion o guion bajo."); return true; }
            if (!AFFINITIES.contains(a)) { msg(sender, "§cAfinidades: celestial, draconica, abismal, natural, ancestral."); return true; }
            if (exists(id)) { msg(sender, "§cYa existe ese monolito."); return true; }
            Block b = p.getTargetBlockExact(8);
            if (b == null || b.getType().isAir()) { msg(sender, "§cMira el bloque central a un máximo de 8 bloques."); return true; }
            String base = path(id) + ".";
            plugin.getConfig().set(base + "world", b.getWorld().getName());
            plugin.getConfig().set(base + "x", b.getX()); plugin.getConfig().set(base + "y", b.getY()); plugin.getConfig().set(base + "z", b.getZ());
            plugin.getConfig().set(base + "nombre", String.join(" ", Arrays.copyOfRange(args, 4, args.length)));
            plugin.getConfig().set(base + "afinidad", a);
            plugin.getConfig().set(base + "activo", true);
            plugin.getConfig().set(base + "radio_mensaje", 15);
            plugin.getConfig().set(base + "radio_elevacion", 10);
            plugin.getConfig().set(base + "elevacion_habilitada", true);
            plugin.getConfig().set(base + "elevacion_altura", 25);
            plugin.getConfig().set(base + "mensaje", "§dUna energía ancestral despierta a tu alrededor. Acércate al núcleo para descubrir sus conexiones.");
            plugin.getConfig().set(base + "cooldown_segundos", 30);
            plugin.getConfig().set(base + "combate_segundos", 10);
            plugin.getConfig().set(base + "destinos", new LinkedHashMap<String, Object>());
            plugin.getConfig().set(base + "stats.viajes", 0);
            plugin.saveConfig(); audit(sender, "crear monolito " + id);
            msg(sender, "§aMonolito §e" + name(id) + "§a registrado en el bloque seleccionado.");
            return true;
        }
        if ((op.equals("borrar") || op.equals("eliminar")) && args.length >= 3) {
            String id = clean(args[2]); if (!exists(id)) { msg(sender, "§cNo existe."); return true; }
            plugin.getConfig().set(path(id), null); plugin.saveConfig(); audit(sender, "borrar monolito " + id);
            msg(sender, "§aRegistro eliminado. La estructura física no se modifica."); return true;
        }
        if (op.equals("estado") && args.length >= 4) {
            String id = clean(args[2]), state = args[3].toLowerCase(Locale.ROOT);
            if (!exists(id) || !(state.equals("activar") || state.equals("desactivar"))) {
                msg(sender, "§cUso: /legado monolito estado <id> activar|desactivar"); return true;
            }
            boolean active = state.equals("activar");
            plugin.getConfig().set(path(id) + ".activo", active);
            plugin.saveConfig(); audit(sender, "estado monolito " + id + "=" + active);
            msg(sender, active ? "§aMonolito activado." : "§cMonolito desactivado.");
            return true;
        }
        if (op.equals("reubicar") && args.length >= 3) {
            String id = clean(args[2]);
            if (!exists(id)) { msg(sender, "§cNo existe ese monolito."); return true; }
            Block block = p.getTargetBlockExact(8);
            if (block == null || block.getType().isAir()) { msg(sender, "§cMira el nuevo bloque central a un máximo de 8 bloques."); return true; }
            String base = path(id) + ".";
            plugin.getConfig().set(base + "world", block.getWorld().getName());
            plugin.getConfig().set(base + "x", block.getX());
            plugin.getConfig().set(base + "y", block.getY());
            plugin.getConfig().set(base + "z", block.getZ());
            plugin.saveConfig(); audit(sender, "reubicar monolito " + id);
            msg(sender, "§aUbicación del monolito actualizada. No se modificó ningún bloque.");
            return true;
        }
        if (op.equals("nombre") && args.length >= 4) {
            String id = clean(args[2]);
            if (!exists(id)) { msg(sender, "§cNo existe ese monolito."); return true; }
            String newName = String.join(" ", Arrays.copyOfRange(args, 3, args.length)).trim();
            if (newName.isEmpty()) { msg(sender, "§cEl nombre no puede quedar vacío."); return true; }
            plugin.getConfig().set(path(id) + ".nombre", newName);
            plugin.saveConfig(); audit(sender, "renombrar monolito " + id);
            msg(sender, "§aNombre actualizado a §f" + newName + "§a.");
            return true;
        }
        if (op.equals("afinidad") && args.length >= 4) {
            String id = clean(args[2]), a = args[3].toLowerCase(Locale.ROOT);
            if (!exists(id) || !AFFINITIES.contains(a)) { msg(sender, "§cMonolito o afinidad inválidos."); return true; }
            plugin.getConfig().set(path(id) + ".afinidad", a); plugin.saveConfig(); audit(sender, "afinidad " + id + "=" + a);
            msg(sender, "§aAfinidad actualizada."); return true;
        }
        if (op.equals("mensaje") && args.length >= 4) {
            String id = clean(args[2]); if (!exists(id)) { msg(sender, "§cNo existe."); return true; }
            plugin.getConfig().set(path(id) + ".mensaje", String.join(" ", Arrays.copyOfRange(args, 3, args.length)).replace("&", "§"));
            plugin.saveConfig(); audit(sender, "mensaje " + id); msg(sender, "§aMensaje de proximidad actualizado."); return true;
        }
        if (op.equals("radio") && args.length >= 4) {
            String id = clean(args[2]); if (!exists(id)) { msg(sender, "§cNo existe."); return true; }
            try { int n = Math.max(1, Math.min(64, Integer.parseInt(args[3]))); plugin.getConfig().set(path(id) + ".radio_mensaje", n); plugin.saveConfig(); audit(sender, "radio " + id + "=" + n); msg(sender, "§aRadio de aviso: " + n + " bloques."); }
            catch (NumberFormatException ex) { msg(sender, "§cNúmero inválido."); } return true;
        }
        if (op.equals("elevacion") && args.length >= 4) {
            String id = clean(args[2]); if (!exists(id)) { msg(sender, "§cNo existe."); return true; }
            boolean enabled = args[3].equalsIgnoreCase("si") || args[3].equalsIgnoreCase("on");
            plugin.getConfig().set(path(id) + ".elevacion_habilitada", enabled);
            if (args.length >= 5) { try { int h = Math.max(5, Math.min(40, Integer.parseInt(args[4]))); plugin.getConfig().set(path(id) + ".elevacion_altura", h); } catch (NumberFormatException ex) { msg(sender, "§cAltura inválida."); return true; } }
            plugin.saveConfig(); audit(sender, "elevacion " + id + "=" + enabled); msg(sender, "§aElevación " + (enabled ? "activada" : "desactivada") + "."); return true;
        }
        if ((op.equals("cooldown") || op.equals("combate")) && args.length >= 4) {
            String id = clean(args[2]); if (!exists(id)) { msg(sender, "§cNo existe."); return true; }
            try { int seconds = Math.max(0, Math.min(op.equals("cooldown") ? 3600 : 300, Integer.parseInt(args[3]))); plugin.getConfig().set(path(id) + (op.equals("cooldown") ? ".cooldown_segundos" : ".combate_segundos"), seconds); plugin.saveConfig(); audit(sender, op + " " + id + "=" + seconds); msg(sender, "§aConfiguración actualizada."); }
            catch (NumberFormatException ex) { msg(sender, "§cNúmero inválido."); } return true;
        }
        if (op.equals("destino") && args.length >= 5) return destinationCommand(p, args);
        if (op.equals("coords") && args.length >= 4) {
            String id = clean(args[2]), dest = clean(args[3]); String dp = path(id) + ".destinos." + dest;
            if (!exists(id) || !plugin.getConfig().isConfigurationSection(dp)) { msg(sender, "§cMonolito o destino inexistente."); return true; }
            Location at = p.getLocation(); Location monolithCore = core(id);
            if (monolithCore == null || !at.getWorld().equals(monolithCore.getWorld())) { msg(sender, "§cEl destino debe estar en el mismo mundo que el monolito."); return true; }
            saveLocation(dp, at); plugin.saveConfig(); audit(sender, "coords " + id + "/" + dest); msg(sender, "§aCoordenadas actualizadas con tu posición."); return true;
        }
        if ((op.equals("descripcion") || op.equals("icono")) && args.length >= (op.equals("descripcion") ? 5 : 5)) {
            String id = clean(args[2]), dest = clean(args[3]), dp = path(id) + ".destinos." + dest;
            if (!plugin.getConfig().isConfigurationSection(dp)) { msg(sender, "§cDestino inexistente."); return true; }
            if (op.equals("descripcion")) plugin.getConfig().set(dp + ".descripcion", String.join(" ", Arrays.copyOfRange(args, 4, args.length)));
            else {
                Material material = Material.matchMaterial(args[4]);
                if (material == null || !material.isItem()) { msg(sender, "§cMaterial de icono inválido."); return true; }
                plugin.getConfig().set(dp + ".icono", material.name());
            }
            plugin.saveConfig(); audit(sender, op + " " + id + "/" + dest); msg(sender, "§aPresentación del destino actualizada."); return true;
        }
        if (op.equals("requisito") && args.length >= 5) {
            String dp = path(clean(args[2])) + ".destinos." + clean(args[3]);
            if (!plugin.getConfig().isConfigurationSection(dp)) { msg(sender, "§cDestino inexistente."); return true; }
            plugin.getConfig().set(dp + ".permiso", args[4].equalsIgnoreCase("ninguno") ? "" : args[4]);
            plugin.saveConfig(); audit(sender, "requisito " + dp); msg(sender, "§aRequisito actualizado."); return true;
        }
        if (op.equals("peligro") && args.length >= 5) {
            String dp = path(clean(args[2])) + ".destinos." + clean(args[3]);
            if (!plugin.getConfig().isConfigurationSection(dp)) { msg(sender, "§cDestino inexistente."); return true; }
            plugin.getConfig().set(dp + ".peligroso", args[4].equalsIgnoreCase("si")); plugin.saveConfig(); audit(sender, "peligro " + dp); msg(sender, "§aConfiguración de confirmación actualizada."); return true;
        }
        if (op.equals("mantenimiento") && args.length >= 4) {
            String id = clean(args[2]); if (!exists(id)) { msg(sender, "§cMonolito inexistente."); return true; }
            String dest = args[3].equalsIgnoreCase("off") ? "" : clean(args[3]);
            ConfigurationSection destinations = plugin.getConfig().getConfigurationSection(path(id) + ".destinos");
            if (!dest.isEmpty() && (destinations == null || !destinations.isConfigurationSection(dest))) { msg(sender, "§cEl destino de mantenimiento no existe."); return true; }
            if (destinations != null) {
                if (dest.isEmpty()) {
                    for (String key : destinations.getKeys(false)) plugin.getConfig().set(path(id) + ".destinos." + key + ".mantenimiento", false);
                } else {
                    plugin.getConfig().set(path(id) + ".destinos." + dest + ".mantenimiento", true);
                }
            }
            plugin.saveConfig(); audit(sender, "mantenimiento " + id + "=" + (dest.isEmpty() ? "off" : dest));
            msg(sender, dest.isEmpty() ? "§aMantenimiento desactivado para todos los destinos." : "§aDestino " + dest + " marcado en mantenimiento; los demás siguen disponibles."); return true;
        }
        if (op.equals("stats") && args.length >= 3) {
            String id = clean(args[2]); if (!exists(id)) { msg(sender, "§cNo existe."); return true; }
            msg(sender, "§e" + name(id) + "§7: §f" + plugin.getConfig().getInt(path(id) + ".stats.viajes") + " viajes totales.");
            ConfigurationSection ds = plugin.getConfig().getConfigurationSection(path(id) + ".destinos");
            if (ds != null) for (String d : ds.getKeys(false)) msg(sender, " §7- " + d + ": §f" + plugin.getConfig().getInt(path(id) + ".destinos." + d + ".viajes") + " viajes, " + plugin.getConfig().getStringList(path(id) + ".destinos." + d + ".jugadores").size() + " jugadores únicos");
            return true;
        }
        msg(sender, "§cSubcomando inválido. Usa /legado monolito."); return true;
    }

    private boolean destinationCommand(Player p, String[] args) {
        String id = clean(args[2]), action = args[3].toLowerCase(Locale.ROOT), dpBase = path(id) + ".destinos.";
        if (!exists(id)) { msg(p, "§cMonolito inexistente."); return true; }
        String dest = clean(args[4]), dp = dpBase + dest;
        if (action.equals("agregar") && args.length >= 7) {
            String category = args[5];
            String canonical = null; for (String c : CATEGORIES) if (c.equalsIgnoreCase(category.replace("_", " "))) canonical = c;
            if (canonical == null) { msg(p, "§cCategorías: Lobby, Mundos, Mazmorras, Eventos, Zonas_especiales."); return true; }
            Location at = p.getLocation(); Location c = core(id);
            if (c == null || !at.getWorld().equals(c.getWorld())) { msg(p, "§cLos destinos deben estar en el mismo mundo que el monolito."); return true; }
            if (plugin.getConfig().isConfigurationSection(dp)) { msg(p, "§cEse destino ya existe."); return true; }
            plugin.getConfig().set(dp + ".nombre", String.join(" ", Arrays.copyOfRange(args, 6, args.length)));
            plugin.getConfig().set(dp + ".categoria", canonical); plugin.getConfig().set(dp + ".activo", true);
            plugin.getConfig().set(dp + ".permiso", ""); plugin.getConfig().set(dp + ".peligroso", false);
            plugin.getConfig().set(dp + ".mantenimiento", false); plugin.getConfig().set(dp + ".viajes", 0);
            saveLocation(dp, at); plugin.saveConfig(); audit(p, "agregar destino " + id + "/" + dest);
            msg(p, "§aDestino registrado en tu posición actual."); return true;
        }
        if (action.equals("borrar") || action.equals("eliminar")) {
            if (!plugin.getConfig().isConfigurationSection(dp)) { msg(p, "§cNo existe."); return true; }
            plugin.getConfig().set(dp, null); plugin.saveConfig(); audit(p, "borrar destino " + id + "/" + dest); msg(p, "§aDestino eliminado."); return true;
        }
        if (action.equals("activar") || action.equals("desactivar")) {
            if (!plugin.getConfig().isConfigurationSection(dp)) { msg(p, "§cNo existe."); return true; }
            plugin.getConfig().set(dp + ".activo", action.equals("activar")); plugin.saveConfig(); audit(p, action + " destino " + id + "/" + dest);
            msg(p, "§aEstado del destino actualizado."); return true;
        }
        msg(p, "§cUso: /legado monolito destino <id> agregar <destino> <categoria> <nombre>"); return true;
    }

    private void saveLocation(String p, Location l) {
        plugin.getConfig().set(p + ".world", l.getWorld().getName());
        plugin.getConfig().set(p + ".x", l.getX()); plugin.getConfig().set(p + ".y", l.getY()); plugin.getConfig().set(p + ".z", l.getZ());
        plugin.getConfig().set(p + ".yaw", l.getYaw()); plugin.getConfig().set(p + ".pitch", l.getPitch());
    }
    private Location readLocation(String p) {
        World w = Bukkit.getWorld(plugin.getConfig().getString(p + ".world", ""));
        if (w == null) return null;
        return new Location(w, plugin.getConfig().getDouble(p + ".x"), plugin.getConfig().getDouble(p + ".y"), plugin.getConfig().getDouble(p + ".z"),
                (float) plugin.getConfig().getDouble(p + ".yaw"), (float) plugin.getConfig().getDouble(p + ".pitch"));
    }

    @EventHandler(ignoreCancelled = true)
    public void onCoreInteract(PlayerInteractEvent e) {
        if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND
                || e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) return;
        Location clicked = e.getClickedBlock().getLocation();
        ConfigurationSection all = plugin.getConfig().getConfigurationSection(ROOT);
        if (all == null) return;
        for (String id : all.getKeys(false)) {
            Location c = core(id);
            if (c != null && plugin.getConfig().getBoolean(path(id) + ".activo", true) && c.getWorld().equals(clicked.getWorld()) && c.getBlockX() == clicked.getBlockX()
                    && c.getBlockY() == clicked.getBlockY() && c.getBlockZ() == clicked.getBlockZ()) {
                e.setCancelled(true); openRoot(e.getPlayer(), id); return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (e.getTo() == null || (e.getFrom().getBlockX() == e.getTo().getBlockX()
                && e.getFrom().getBlockY() == e.getTo().getBlockY() && e.getFrom().getBlockZ() == e.getTo().getBlockZ())) return;
        Player p = e.getPlayer();
        ConfigurationSection all = plugin.getConfig().getConfigurationSection(ROOT);
        if (all == null) return;
        Set<String> was15 = inRange15.computeIfAbsent(p.getUniqueId(), k -> new HashSet<>());
        Set<String> was10 = inRange10.computeIfAbsent(p.getUniqueId(), k -> new HashSet<>());
        for (String id : all.getKeys(false)) {
            Location c = core(id); if (c == null || !plugin.getConfig().getBoolean(path(id) + ".activo", true) || !c.getWorld().equals(e.getTo().getWorld())) { was15.remove(id); was10.remove(id); continue; }
            double d2 = c.distanceSquared(e.getTo());
            double r15 = plugin.getConfig().getDouble(path(id) + ".radio_mensaje", 15);
            if (d2 <= r15 * r15) {
                if (was15.add(id)) {
                    String message = plugin.getConfig().getString(path(id) + ".mensaje", "§dUn monolito antiguo resuena cerca de ti.");
                    p.sendMessage(message.replace("{monolito}", name(id)).replace("{afinidad}", affinity(id)));
                    playActivation(p, id, c);
                }
            } else was15.remove(id);
            double liftRadius = Math.max(1.0, plugin.getConfig().getDouble(path(id) + ".radio_elevacion", 10));
            if (d2 <= liftRadius * liftRadius) {
                if (was10.add(id) && plugin.getConfig().getBoolean(path(id) + ".elevacion_habilitada", true)) elevate(p, id, c);
            } else was10.remove(id);
        }
    }

    private void elevate(Player p, String id, Location c) {
        UUID playerId = p.getUniqueId();
        long now = System.currentTimeMillis();
        if (activeLifts.contains(playerId) || now - lastLift.getOrDefault(playerId, 0L) < 60000L
                || p.isInsideVehicle() || p.isGliding() || p.isFlying()) return;

        int height = Math.max(5, Math.min(40, plugin.getConfig().getInt(path(id) + ".elevacion_altura", 25)));
        Location start = p.getLocation().clone();
        Location target = start.clone();
        target.setY(c.getY() + height);
        if (target.getY() <= start.getY()) return;
        if (!safeLanding(target) || !clearColumn(start, target)) {
            p.sendMessage(PREFIX + "§7El ascensor mágico está temporalmente bloqueado: no hay una columna y plataforma seguras a " + height + " bloques.");
            return;
        }

        final double totalHeight = target.getY() - start.getY();
        activeLifts.add(playerId);
        lastLift.put(playerId, now);
        p.sendMessage(PREFIX + "§dEl núcleo te eleva mediante su energía...");
        new BukkitRunnable() {
            double moved = 0;
            private void stopLift() { activeLifts.remove(playerId); cancel(); }
            @Override public void run() {
                if (!p.isOnline() || !activeLifts.contains(playerId) || !p.getWorld().equals(start.getWorld()) || p.isInsideVehicle()
                        || p.isGliding() || p.isFlying()
                        || Math.abs(p.getLocation().getX() - start.getX()) > 0.15
                        || Math.abs(p.getLocation().getZ() - start.getZ()) > 0.15
                        || Math.abs(p.getLocation().getY() - (start.getY() + moved)) > 1.0
                        || !safeLanding(target)) {
                    if (p.isOnline()) p.sendMessage(PREFIX + "§cLa elevación fue cancelada porque cambió tu posición o la zona dejó de ser segura.");
                    stopLift(); return;
                }
                if (moved >= totalHeight) { stopLift(); return; }
                double step = Math.min(0.5, totalHeight - moved);
                Location next = p.getLocation().clone().add(0, step, 0);
                if (!next.getBlock().isPassable() || !next.clone().add(0, 1, 0).getBlock().isPassable()) {
                    p.sendMessage(PREFIX + "§cLa elevación se detuvo por un obstáculo."); stopLift(); return;
                }
                if (!p.teleport(next)) { stopLift(); return; }
                moved += step;
                p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation().add(0, 0.2, 0), 3, 0.25, 0.2, 0.25, 0.01);
                if (moved >= totalHeight) {
                    Location land = target.clone();
                    land.setYaw(p.getLocation().getYaw()); land.setPitch(p.getLocation().getPitch());
                    if (safeLanding(land) && p.teleport(land)) p.sendMessage(PREFIX + "§aHas alcanzado la plataforma superior.");
                    else p.sendMessage(PREFIX + "§cNo se pudo completar el aterrizaje; la elevación se detuvo.");
                    stopLift();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private boolean safeLanding(Location l) {
        if (l == null || l.getWorld() == null) return false;
        World world = l.getWorld();
        int y = l.getBlockY();
        if (y <= world.getMinHeight() || y + 1 >= world.getMaxHeight()) return false;
        if (!world.getWorldBorder().isInside(l)) return false;
        Block feet = l.getBlock();
        Block head = l.clone().add(0, 1, 0).getBlock();
        Block floor = l.clone().add(0, -1, 0).getBlock();
        return feet.isPassable() && head.isPassable() && floor.getType().isSolid() && !floor.isLiquid()
                && !isHazardous(feet) && !isHazardous(head) && !isHazardous(floor);
    }

    private boolean isHazardous(Block block) {
        Material type = block.getType();
        return type == Material.CACTUS || type == Material.MAGMA_BLOCK || type == Material.FIRE
                || type == Material.SOUL_FIRE || type == Material.CAMPFIRE || type == Material.SOUL_CAMPFIRE
                || type == Material.SWEET_BERRY_BUSH || type == Material.WITHER_ROSE
                || type == Material.POWDER_SNOW || type == Material.POINTED_DRIPSTONE;
    }

    private boolean clearColumn(Location from, Location to) {
        if (from == null || to == null || from.getWorld() == null || !from.getWorld().equals(to.getWorld())) return false;
        if (!from.getWorld().getWorldBorder().isInside(to)) return false;
        double low = Math.min(from.getY(), to.getY());
        double high = Math.max(from.getY(), to.getY()) + 1.8;
        if (low <= from.getWorld().getMinHeight() || high >= from.getWorld().getMaxHeight()) return false;
        for (double check = low; check <= high; check += 0.5) {
            Location at = from.clone(); at.setY(check);
            if (!at.getBlock().isPassable() || !at.clone().add(0, 1, 0).getBlock().isPassable()) return false;
        }
        return true;
    }

    private void ambientEffects() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            ConfigurationSection all = plugin.getConfig().getConfigurationSection(ROOT); if (all == null) return;
            for (String id : all.getKeys(false)) {
                Location c = core(id);
                if (c != null && plugin.getConfig().getBoolean(path(id) + ".activo", true)
                        && c.getWorld().equals(p.getWorld()) && c.distanceSquared(p.getLocation()) <= 100) ambient(p, id, c);
            }
        }
    }
    private void ambient(Player p, String id, Location c) {
        Particle particle = particle(affinity(id));
        p.spawnParticle(particle, c.clone().add(0.5, 1.1, 0.5), 2, 0.35, 0.5, 0.35, 0.01);
    }
    private Particle particle(String a) {
        switch (a) {
            case "celestial": return Particle.END_ROD;
            case "draconica": return Particle.FLAME;
            case "abismal": return Particle.SOUL;
            case "natural": return Particle.HAPPY_VILLAGER;
            default: return Particle.ENCHANT;
        }
    }
    private void playActivation(Player p, String id, Location c) {
        Sound sound;
        switch (affinity(id)) {
            case "celestial": sound = Sound.BLOCK_AMETHYST_BLOCK_CHIME; break;
            case "draconica": sound = Sound.ENTITY_ENDER_DRAGON_GROWL; break;
            case "abismal": sound = Sound.BLOCK_RESPAWN_ANCHOR_CHARGE; break;
            case "natural": sound = Sound.BLOCK_AMETHYST_BLOCK_RESONATE; break;
            default: sound = Sound.BLOCK_BEACON_ACTIVATE;
        }
        p.playSound(c, sound, 0.65f, 1.0f);
    }

    private Inventory createMenu(String kind, String monolith, String category, int page, int size, String title) {
        MenuHolder holder = new MenuHolder(kind, monolith, category, page);
        Inventory inventory = Bukkit.createInventory(holder, size, title);
        holder.inventory = inventory;
        return inventory;
    }

    private ItemStack item(Material material, String title, List<String> lore, String action, String id) {
        ItemStack stack = new ItemStack(material); ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(title); meta.setLore(lore);
        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, action);
        if (id != null) meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, id);
        stack.setItemMeta(meta); return stack;
    }
    private void openRoot(Player p, String id) {
        Inventory inv = createMenu("root", id, "", 0, 27, "§5Núcleo del Legado");
        inv.setItem(11, item(Material.LODESTONE, "§6Monolito / Núcleo del Legado", Arrays.asList("§7Explora los destinos oficiales", "§eClic para continuar"), "open_official", id));
        inv.setItem(15, item(Material.AMETHYST_SHARD, "§dLegado del Jugador", Arrays.asList("§7Núcleos personales y estructuras propias", "§6Próximamente"), "coming", id));
        p.openInventory(inv);
    }

    private void openCategories(Player p, String id, int page) {
        Inventory inv = createMenu("categories", id, "", page, 54, "§5Monolito: " + name(id));
        Material[] icons = {Material.LODESTONE, Material.GRASS_BLOCK, Material.IRON_SWORD, Material.FIREWORK_ROCKET, Material.END_CRYSTAL};
        for (int i = 0; i < CATEGORIES.size(); i++) inv.setItem(10 + i * 2, item(icons[i], "§b" + CATEGORIES.get(i),
                Arrays.asList("§7Explorar destinos de esta categoría", "§eClic para abrir"), "category", CATEGORIES.get(i)));
        inv.setItem(4, item(Material.AMETHYST_CLUSTER, "§dAfinidad: " + affinity(id).toUpperCase(Locale.ROOT), Arrays.asList("§7Energía y efectos propios del monolito", "§7Nombre: §f" + name(id)), "none", id));
        inv.setItem(45, item(Material.NETHER_STAR, "§6Favoritos", Collections.singletonList("§7Tus destinos guardados"), "favorites", id));
        inv.setItem(49, item(Material.BOOK, "§eHistorial", Collections.singletonList("§7Tus últimos viajes"), "history", id));
        inv.setItem(53, item(Material.BARRIER, "§cCerrar", Collections.emptyList(), "close", id));
        p.openInventory(inv);
    }
    private void openDestinations(Player p, String id, String category, int page) {
        Inventory inv = createMenu("destinations", id, category, page, 54, "§5" + category + " · " + name(id));
        ConfigurationSection ds = plugin.getConfig().getConfigurationSection(path(id) + ".destinos");
        if (ds != null) {
            List<String> ids = new ArrayList<>();
            for (String candidate : ds.getKeys(false)) {
                if (plugin.getConfig().getString(path(id) + ".destinos." + candidate + ".categoria", "").equalsIgnoreCase(category)) ids.add(candidate);
            }
            Collections.sort(ids);
            int start = page * 45, slot = 0;
            for (int i = start; i < Math.min(ids.size(), start + 45); i++) {
                String d = ids.get(i), dp = path(id) + ".destinos." + d;
                boolean active = plugin.getConfig().getBoolean(dp + ".activo", true);
                String req = plugin.getConfig().getString(dp + ".permiso", "");
                boolean allowed = req.isEmpty() || p.hasPermission(req);
                boolean maint = plugin.getConfig().getBoolean(dp + ".mantenimiento", false);
                Material icon = active && allowed && !maint ? Material.matchMaterial(plugin.getConfig().getString(dp + ".icono", "ENDER_PEARL")) : Material.BARRIER;
                if (icon == null) icon = Material.ENDER_PEARL;
                List<String> lore = new ArrayList<>();
                String description = plugin.getConfig().getString(dp + ".descripcion", "");
                if (!description.isEmpty()) lore.add("§7" + description);
                lore.add("§7Mundo: " + plugin.getConfig().getString(dp + ".world"));
                lore.add(active ? "§aDisponible" : "§cCerrado");
                if (!allowed) lore.add("§cRequisito: " + req);
                if (maint) lore.add("§cEn mantenimiento");
                lore.add("§eClic para ver detalles"); lore.add("§eClic derecho para favorito");
                inv.setItem(slot++, item(icon, "§b" + plugin.getConfig().getString(dp + ".nombre", d), lore, "destination", d));
                if (slot >= 45) break;
            }
        }
        inv.setItem(45, item(Material.ARROW, "§eVolver", Collections.emptyList(), "back", id));
        inv.setItem(49, item(Material.PAPER, "§7Página " + (page + 1), Collections.singletonList("§7Usa las flechas para navegar"), "none", id));
        if (page > 0) inv.setItem(48, item(Material.SPECTRAL_ARROW, "§eAnterior", Collections.emptyList(), "prev", id));
        int totalPages = ds == null ? 1 : Math.max(1, (int) Math.ceil(ds.getKeys(false).stream()
                .filter(candidate -> plugin.getConfig().getString(path(id) + ".destinos." + candidate + ".categoria", "").equalsIgnoreCase(category)).count() / 45.0));
        if (page + 1 < totalPages) inv.setItem(50, item(Material.SPECTRAL_ARROW, "§eSiguiente", Collections.emptyList(), "next", id));
        p.openInventory(inv);
    }
    private void openConfirm(Player p, String id, String dest) {
        String dp = path(id) + ".destinos." + dest;
        Inventory inv = createMenu("confirm", id, dest, 0, 27, "§6Confirmar viaje");
        inv.setItem(11, item(Material.LIME_CONCRETE, "§aConfirmar viaje", Arrays.asList("§7Destino: §f" + plugin.getConfig().getString(dp + ".nombre", dest), "§7Mundo actual: §f" + p.getWorld().getName()), "confirm", dest));
        inv.setItem(15, item(Material.RED_CONCRETE, "§cCancelar", Collections.emptyList(), "back", id));
        if (plugin.getConfig().getBoolean(dp + ".peligroso", false)) inv.setItem(13, item(Material.TNT, "§cZona peligrosa", Collections.singletonList("§7El viaje puede ser arriesgado."), "warning", dest));
        p.openInventory(inv);
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof MenuHolder) e.setCancelled(true);
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player) || !(e.getInventory().getHolder() instanceof MenuHolder)) return;
        e.setCancelled(true); Player p = (Player) e.getWhoClicked(); MenuHolder h = (MenuHolder) e.getInventory().getHolder();
        if (e.getRawSlot() < 0 || e.getRawSlot() >= e.getInventory().getSize()) return;
        ItemStack stack = e.getCurrentItem(); if (stack == null || !stack.hasItemMeta()) return;
        String action = stack.getItemMeta().getPersistentDataContainer().get(actionKey, PersistentDataType.STRING);
        String id = stack.getItemMeta().getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
        if (action == null) return;
        switch (action) {
            case "close": p.closeInventory(); return;
            case "open_official": openCategories(p, h.monolith, 0); return;
            case "coming": msg(p, "§dEl sistema Legado del Jugador estará disponible próximamente."); return;
            case "category": openDestinations(p, h.monolith, id, 0); return;
            case "back": if (h.kind.equals("confirm")) openDestinations(p, h.monolith, categoryFor(h.monolith, h.category), 0); else if (h.kind.equals("destinations")) openCategories(p, h.monolith, 0); else openRoot(p, h.monolith); return;
            case "prev": openDestinations(p, h.monolith, h.category, Math.max(0, h.page - 1)); return;
            case "next": openDestinations(p, h.monolith, h.category, h.page + 1); return;
            case "destination":
                String targetMonolith = h.monolith, targetDest = id;
                if (h.kind.equals("saved") && id.contains("/")) { String[] saved = id.split("/", 2); targetMonolith = saved[0]; targetDest = saved[1]; }
                if (e.isRightClick()) { toggleFavorite(p, targetMonolith, targetDest); return; }
                String dp = path(targetMonolith) + ".destinos." + targetDest;
                if (!plugin.getConfig().getBoolean(dp + ".activo", true)) { msg(p, "§cEste destino está cerrado."); return; }
                String permission = plugin.getConfig().getString(dp + ".permiso", "");
                if (!permission.isEmpty() && !p.hasPermission(permission)) { msg(p, "§cNo cumples el requisito de acceso."); return; }
                if (plugin.getConfig().getBoolean(dp + ".mantenimiento", false)) { msg(p, "§cEste destino está en mantenimiento."); return; }
                openConfirm(p, targetMonolith, targetDest); return;
            case "confirm": beginTravel(p, h.monolith, id); return;
            case "favorites": openSaved(p, h.monolith, true); return;
            case "history": openSaved(p, h.monolith, false); return;
            default: return;
        }
    }
    private void toggleFavorite(Player p, String monolith, String dest) {
        String key = "favoritos." + p.getUniqueId();
        String value = monolith + "/" + dest;
        List<String> values = plugin.getConfig().getStringList(key);
        if (values.remove(value)) msg(p, "§eDestino quitado de favoritos.");
        else { values.add(0, value); while (values.size() > 20) values.remove(values.size() - 1); msg(p, "§aDestino añadido a favoritos."); }
        plugin.getConfig().set(key, values); plugin.saveConfig();
    }
    private String categoryFor(String id, String dest) { return plugin.getConfig().getString(path(id) + ".destinos." + dest + ".categoria", "Lobby"); }
    private void openSaved(Player p, String id, boolean favorites) {
        String key = (favorites ? "favoritos." : "historial.") + p.getUniqueId();
        List<String> values = plugin.getConfig().getStringList(key);
        Inventory inv = createMenu("saved", id, "", 0, 54, favorites ? "§6Destinos favoritos" : "§eHistorial de viajes");
        int slot = 0;
        for (String entry : values) {
            String[] bits = entry.split("/", 2); if (bits.length != 2 || !exists(bits[0])) continue;
            String dp = path(bits[0]) + ".destinos." + bits[1];
            if (!plugin.getConfig().isConfigurationSection(dp)) continue;
            inv.setItem(slot++, item(Material.ENDER_PEARL, "§b" + plugin.getConfig().getString(dp + ".nombre", bits[1]),
                    Collections.singletonList("§7" + bits[0] + " / " + bits[1]), "destination", entry));
            if (slot >= 45) break;
        }
        inv.setItem(49, item(Material.ARROW, "§eVolver", Collections.emptyList(), "back", id)); p.openInventory(inv);
    }
    private void beginTravel(Player p, String id, String dest) {
        String dp = path(id) + ".destinos." + dest;
        Location target = readLocation(dp), origin = p.getLocation();
        if (!exists(id) || !plugin.getConfig().getBoolean(path(id) + ".activo", true)
                || !plugin.getConfig().isConfigurationSection(dp)
                || target == null || core(id) == null || !target.getWorld().equals(core(id).getWorld())) {
            msg(p, "§cDestino inválido: los monolitos solo viajan dentro de su mismo mundo."); return;
        }
        if (!plugin.getConfig().getBoolean(dp + ".activo", true)) { msg(p, "§cEste destino está cerrado."); return; }
        String permission = plugin.getConfig().getString(dp + ".permiso", "");
        if (!permission.isEmpty() && !p.hasPermission(permission)) { msg(p, "§cNo cumples el requisito de acceso."); return; }
        if (plugin.getConfig().getBoolean(dp + ".mantenimiento", false)) { msg(p, "§cEste destino está en mantenimiento."); return; }
        if (!safeLanding(target)) { msg(p, "§cEl destino no tiene suelo y espacio seguros."); return; }
        UUID playerId = p.getUniqueId();
        if (activeTravels.contains(playerId)) { msg(p, "§cYa tienes un viaje en preparación."); return; }
        long now = System.currentTimeMillis();
        long cooldown = plugin.getConfig().getLong(path(id) + ".cooldown_segundos", 30) * 1000L;
        if (now - lastTravel.getOrDefault(p.getUniqueId(), 0L) < cooldown) { msg(p, "§cDebes esperar antes de volver a viajar."); return; }
        long combat = plugin.getConfig().getLong(path(id) + ".combate_segundos", 10) * 1000L;
        if (now - lastCombat.getOrDefault(p.getUniqueId(), 0L) < combat) { msg(p, "§cNo puedes viajar mientras estás en combate."); return; }
        p.closeInventory(); msg(p, "§ePreparando el viaje. No te muevas durante 3 segundos...");
        activeTravels.add(playerId);
        travelStarted.put(playerId, now);
        new BukkitRunnable() {
            int ticks = 60;
            @Override public void run() {
                Location currentTarget = readLocation(dp);
                Location currentCore = core(id);
                if (!p.isOnline() || !activeTravels.contains(playerId) || !exists(id) || !plugin.getConfig().getBoolean(path(id) + ".activo", true) || !plugin.getConfig().isConfigurationSection(dp)
                        || currentTarget == null || currentCore == null
                        || !currentTarget.getWorld().equals(currentCore.getWorld())
                        || !currentTarget.equals(target)
                        || !p.getWorld().equals(origin.getWorld()) || p.getLocation().distanceSquared(origin) > 0.5
                        || !safeLanding(target) || !plugin.getConfig().getBoolean(dp + ".activo", true)
                        || (!plugin.getConfig().getString(dp + ".permiso", "").isEmpty()
                        && !p.hasPermission(plugin.getConfig().getString(dp + ".permiso", "")))
                        || plugin.getConfig().getBoolean(dp + ".mantenimiento", false)
                        || System.currentTimeMillis() - lastCombat.getOrDefault(p.getUniqueId(), 0L)
                        < plugin.getConfig().getLong(path(id) + ".combate_segundos", 10) * 1000L) {
                    if (p.isOnline()) msg(p, "§cViaje cancelado: cambió tu estado, el acceso o la seguridad del destino.");
                    activeTravels.remove(playerId); travelStarted.remove(playerId); cancel(); return;
                }
                if (--ticks <= 0) {
                    if (!p.teleport(target)) { msg(p, "§cNo se pudo completar el viaje."); activeTravels.remove(playerId); travelStarted.remove(playerId); cancel(); return; }
                    lastTravel.put(p.getUniqueId(), System.currentTimeMillis());
                    plugin.getConfig().set(path(id) + ".stats.viajes", plugin.getConfig().getInt(path(id) + ".stats.viajes") + 1);
                    plugin.getConfig().set(dp + ".viajes", plugin.getConfig().getInt(dp + ".viajes") + 1);
                    List<String> uniquePlayers = plugin.getConfig().getStringList(dp + ".jugadores");
                    if (!uniquePlayers.contains(p.getUniqueId().toString())) { uniquePlayers.add(p.getUniqueId().toString()); plugin.getConfig().set(dp + ".jugadores", uniquePlayers); }
                    addSaved("historial." + p.getUniqueId(), id + "/" + dest, 10);
                    plugin.saveConfig();
                    p.getWorld().spawnParticle(particle(affinity(id)), p.getLocation(), 35, 0.5, 0.8, 0.5, 0.08);
                    p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.1f);
                    msg(p, "§aHas viajado a §e" + plugin.getConfig().getString(dp + ".nombre", dest) + "§a.");
                    activeTravels.remove(playerId); travelStarted.remove(playerId); cancel();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }
    private void addSaved(String key, String value, int max) {
        List<String> list = plugin.getConfig().getStringList(key); list.remove(value); list.add(0, value);
        while (list.size() > max) list.remove(list.size() - 1); plugin.getConfig().set(key, list);
    }
    @EventHandler(ignoreCancelled = true) public void onDamage(EntityDamageByEntityEvent e) {
        long now = System.currentTimeMillis();
        if (e.getEntity() instanceof Player) lastCombat.put(e.getEntity().getUniqueId(), now);
        if (e.getDamager() instanceof Player) lastCombat.put(e.getDamager().getUniqueId(), now);
        if (e.getDamager() instanceof org.bukkit.entity.Projectile) {
            Object shooter = ((org.bukkit.entity.Projectile) e.getDamager()).getShooter();
            if (shooter instanceof Player) lastCombat.put(((Player) shooter).getUniqueId(), now);
        }
    }
    @EventHandler public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId(); inRange15.remove(id); inRange10.remove(id); lastLift.remove(id);
        activeTravels.remove(id); activeLifts.remove(id); travelStarted.remove(id);
    }
    private boolean isRegisteredCore(Block block) {
        ConfigurationSection all = plugin.getConfig().getConfigurationSection(ROOT);
        if (all == null || block == null) return false;
        Location b = block.getLocation();
        for (String id : all.getKeys(false)) {
            Location coreLocation = core(id);
            if (coreLocation != null && coreLocation.getWorld().equals(b.getWorld())
                    && coreLocation.getBlockX() == b.getBlockX() && coreLocation.getBlockY() == b.getBlockY()
                    && coreLocation.getBlockZ() == b.getBlockZ()) return true;
        }
        return false;
    }

    @EventHandler(ignoreCancelled = true)
    public void protectCore(BlockBreakEvent e) {
        if (isRegisteredCore(e.getBlock()) && !e.getPlayer().hasPermission("aetherium.legado.admin")) {
            e.setCancelled(true);
            msg(e.getPlayer(), "§cEl núcleo del monolito está protegido.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void protectCoreFromBurn(BlockBurnEvent e) {
        if (isRegisteredCore(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void protectCoreFromBlockExplosion(BlockExplodeEvent e) {
        e.blockList().removeIf(this::isRegisteredCore);
    }

    @EventHandler(ignoreCancelled = true)
    public void protectCoreFromEntityExplosion(EntityExplodeEvent e) {
        e.blockList().removeIf(this::isRegisteredCore);
    }

    @EventHandler(ignoreCancelled = true)
    public void protectCoreFromPiston(BlockPistonExtendEvent e) {
        if (e.getBlocks().stream().anyMatch(this::isRegisteredCore)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void protectCoreFromPistonRetract(BlockPistonRetractEvent e) {
        if (e.getBlocks().stream().anyMatch(this::isRegisteredCore)) e.setCancelled(true);
    }

    private static final class MenuHolder implements InventoryHolder {
        final String kind, monolith, category; final int page; private Inventory inventory;
        MenuHolder(String kind, String monolith, String category, int page) { this.kind = kind; this.monolith = monolith; this.category = category; this.page = page; }
        @Override public Inventory getInventory() { return inventory; }
    }
}
