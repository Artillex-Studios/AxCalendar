package com.artillexstudios.axcalendar.libraries;

import com.artillexstudios.axapi.AxPlugin;
import com.artillexstudios.axapi.dependencies.DependencyManagerWrapper;
import com.artillexstudios.axapi.libraries.Library;
import com.artillexstudios.axapi.libraries.Relocation;
import com.artillexstudios.axapi.utils.file.FileUtils;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

public enum Libraries {

    MYSQL_CONNECTOR("com{}mysql:mysql-connector-j:9.2.0", relocation("com{}mysql", "com.artillexstudios.axcalendar.libs.mysql")),

    SQLITE_JDBC("org{}xerial:sqlite-jdbc:3.49.1.0"),

    H2_JDBC("com{}h2database:h2:2.1.214"),

    POSTGRESQL("org{}postgresql:postgresql:42.7.5", relocation("org{}postgresql", "com.artillexstudios.axcalendar.libs.postgresql")),

    HIKARICP("com{}zaxxer:HikariCP:7.1.0", relocation("com{}zaxxer{}hikari", "com.artillexstudios.axcalendar.libs.hikari"));

    private final List<Relocation> relocations = new ArrayList<>();
    private final Library library;

    public static void load(AxPlugin plugin, DependencyManagerWrapper manager) {
        final File legacyLibraries = new File(plugin.getDataFolder(), "libs");
        if (legacyLibraries.exists()) {
            FileUtils.deleteNested(legacyLibraries.toPath());
        }

        for (Libraries library : required(databaseType(plugin))) {
            for (Relocation relocation : library.relocations) {
                manager.relocate(relocation);
            }
            manager.dependency(library.library);
        }
    }

    @NotNull
    private static String databaseType(@NotNull AxPlugin plugin) {
        final File configFile = new File(plugin.getDataFolder(), "config.yml");
        if (!configFile.isFile()) return "h2";
        final String type = YamlConfiguration.loadConfiguration(configFile).getString("database.type", "h2");
        return type == null ? "h2" : type.trim().toLowerCase(Locale.ROOT);
    }

    @NotNull
    private static EnumSet<Libraries> required(@NotNull String databaseType) {
        return switch (databaseType) {
            case "mysql" -> EnumSet.of(MYSQL_CONNECTOR, HIKARICP);
            case "postgresql" -> EnumSet.of(POSTGRESQL, HIKARICP);
            case "sqlite" -> EnumSet.of(SQLITE_JDBC);
            default -> EnumSet.of(H2_JDBC);
        };
    }

    private static Relocation relocation(String from, String to) {
        return new Relocation(from.replace("{}", "."), to);
    }

    Libraries(String lib, Relocation... relocation) {
        this(lib);
        this.relocations.addAll(Arrays.stream(relocation).toList());
    }

    Libraries(String lib) {
        String[] split = lib.replace("{}", ".").split(":");
        this.library = new Library(split[0], split[1], split[2], null, List.of());
    }
}
