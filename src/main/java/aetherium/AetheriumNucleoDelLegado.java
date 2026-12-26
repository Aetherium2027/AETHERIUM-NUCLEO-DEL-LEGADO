package aetherium;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

public final class AetheriumNucleoDelLegado extends JavaPlugin {
    private MonolithManager monoliths;

    private List<String> completeLegacyCommand(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return matching(Collections.singletonList("monolito"), args[0]);
        if (!args[0].equalsIgnoreCase("monolito")) return Collections.emptyList();

        List<String> operations = Arrays.asList("ayuda", "lista", "crear", "borrar", "eliminar", "info", "destinos",
                "estado", "reubicar", "nombre", "destino", "coords", "afinidad", "mensaje", "radio",
                "elevacion", "cooldown", "combate", "descripcion", "icono", "requisito", "peligro",
                "mantenimiento", "stats", "verificar");
        if (args.length == 2) return matching(operations, args[1]);

        ConfigurationSection monoliths = getConfig().getConfigurationSection("monolitos");
        List<String> ids = monoliths == null ? new ArrayList<>() : new ArrayList<>(monoliths.getKeys(false));
        String op = args[1].toLowerCase(Locale.ROOT);
        if (args.length == 3 && Arrays.asList("borrar", "eliminar", "info", "destinos", "estado", "reubicar",
                "nombre", "stats", "afinidad", "mensaje", "radio", "elevacion", "cooldown", "combate",
                "destino", "coords", "descripcion", "icono", "requisito", "peligro", "mantenimiento", "verificar").contains(op)) return matching(ids, args[2]);

        if (op.equals("crear") && args.length == 4)
            return matching(Arrays.asList("celestial", "draconica", "abismal", "natural", "ancestral"), args[3]);
        if (op.equals("afinidad") && args.length == 4)
            return matching(Arrays.asList("celestial", "draconica", "abismal", "natural", "ancestral"), args[3]);
        if (op.equals("elevacion") && args.length == 4)
            return matching(Arrays.asList("si", "no"), args[3]);
        if (op.equals("estado") && args.length == 4)
            return matching(Arrays.asList("activar", "desactivar"), args[3]);
        if (op.equals("peligro") && args.length == 5)
            return matching(Arrays.asList("si", "no"), args[4]);
        if (op.equals("mantenimiento") && args.length == 4) {
            List<String> values = new ArrayList<>();
            values.add("off");
            if (args.length >= 3 && getConfig().isConfigurationSection("monolitos." + args[2] + ".destinos"))
                values.addAll(getConfig().getConfigurationSection("monolitos." + args[2] + ".destinos").getKeys(false));
            return matching(values, args[3]);
        }
        if (op.equals("destino") && args.length == 4)
            return matching(Arrays.asList("agregar", "activar", "desactivar", "borrar", "eliminar"), args[3]);
        if (op.equals("destino") && args.length == 5 && !args[3].equalsIgnoreCase("agregar")) {
            ConfigurationSection destinations = getConfig().getConfigurationSection("monolitos." + args[2] + ".destinos");
            return matching(destinations == null ? Collections.emptyList() : new ArrayList<>(destinations.getKeys(false)), args[4]);
        }
        if (op.equals("destino") && args.length == 6 && args[3].equalsIgnoreCase("agregar"))
            return matching(Arrays.asList("Lobby", "Mundos", "Mazmorras", "Eventos", "Zonas_especiales"), args[5]);
        if (op.equals("coords") && args.length == 4) {
            ConfigurationSection destinations = getConfig().getConfigurationSection("monolitos." + args[2] + ".destinos");
            return matching(destinations == null ? Collections.emptyList() : new ArrayList<>(destinations.getKeys(false)), args[3]);
        }
        if ((op.equals("descripcion") || op.equals("icono") || op.equals("requisito") || op.equals("peligro"))
                && args.length == 4) {
            ConfigurationSection destinations = getConfig().getConfigurationSection("monolitos." + args[2] + ".destinos");
            return matching(destinations == null ? Collections.emptyList() : new ArrayList<>(destinations.getKeys(false)), args[3]);
        }
        if (op.equals("requisito") && args.length == 5) return matching(Collections.singletonList("ninguno"), args[4]);
        return Collections.emptyList();
    }

    private List<String> matching(List<String> values, String token) {
        String prefix = token.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String value : values) if (value.toLowerCase(Locale.ROOT).startsWith(prefix)) result.add(value);
        return result;
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        monoliths = new MonolithManager(this);
        monoliths.start();
        PluginCommand legado = Objects.requireNonNull(getCommand("legado"), "Command 'legado' missing from plugin.yml");
        legado.setExecutor((sender, command, label, args) -> {
            if (args.length == 0 || !args[0].equalsIgnoreCase("monolito")) {
                sender.sendMessage("§6[AETHERIUM] §eUsa /legado monolito ayuda.");
                return true;
            }
            return monoliths.handleCommand(sender, args);
        });
        legado.setTabCompleter(this::completeLegacyCommand);
        getLogger().info("Núcleo del Legado habilitado. Sistema de monolitos listo.");
    }

    @Override
    public void onDisable() {
        if (monoliths != null) monoliths.shutdown();
        getLogger().info("Núcleo del Legado deshabilitado.");
    }
}
