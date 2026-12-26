package aetherium;

import java.util.Objects;
import org.bukkit.plugin.java.JavaPlugin;

public final class AetheriumNucleoDelLegado extends JavaPlugin {
    private MonolithManager monoliths;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        monoliths = new MonolithManager(this);
        monoliths.start();
        Objects.requireNonNull(getCommand("legado"), "Command 'legado' missing from plugin.yml")
                .setExecutor((sender, command, label, args) -> {
                    if (args.length == 0 || !args[0].equalsIgnoreCase("monolito")) {
                        sender.sendMessage("§6[AETHERIUM] §eUsa /legado monolito para ver la ayuda.");
                        return true;
                    }
                    return monoliths.handleCommand(sender, args);
                });
        getLogger().info("Núcleo del Legado habilitado. Sistema de monolitos listo.");
    }
}
