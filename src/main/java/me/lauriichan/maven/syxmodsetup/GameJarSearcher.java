package me.lauriichan.maven.syxmodsetup;

import static me.lauriichan.maven.syxmodsetup.PluginConstant.*;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Dependency;
import org.apache.maven.project.MavenProject;
import org.jooq.impl.DSL;

import com.sun.jna.Platform;
import com.sun.jna.platform.win32.Advapi32Util;
import com.sun.jna.platform.win32.WinReg;

import me.lauriichan.laylib.json.IJson;
import me.lauriichan.laylib.json.JsonArray;
import me.lauriichan.laylib.json.JsonObject;
import me.lauriichan.laylib.json.JsonType;
import me.lauriichan.laylib.json.io.JsonParser;
import me.lauriichan.maven.syxmodsetup.steam.SteamApi;
import me.lauriichan.maven.syxmodsetup.steam.SteamNative;

final class GameJarSearcher {

    private static final Path[] EMPTY = new Path[0];
    
    public static record ChoosenPath(Path path, Dependency dependency) {}

    private GameJarSearcher() {
        throw new UnsupportedOperationException();
    }

    static final Path detectGameJar(MavenSession session) {
        Path output;
        // Variables
        {
            for (String string : new String[] {
                session.getUserProperties().getProperty("gamedir.songsofsyx"),
                System.getenv("GAME_DIR_SONGS_OF_SYX")
            }) {
                if ((output = gameJar(string)) != null) {
                    return output;
                }
            }
        }
        // Steam
        {
            try (SteamNative steamNative = new SteamNative()) {
                try (SteamApi api = steamNative.newApi(STEAM_APP_ID)) {
                    if ((output = gameJar(api.appInstallDir().orElse(null))) != null) {
                        return output;
                    }
                }
            } catch (Throwable _ignore) {
            }
        }
        return bruteForceSearch();
    }

    static final Path chooseGameJar(MavenSession session, MavenProject project, Dependency dependency, Path defaultGamePath) {
        Path output;
        // Properties
        {
            if ((output = gameJar(project.getProperties().getProperty("gamedir.songsofsyx"))) != null) {
                return output;
            }
        }
        // Dependencies
        {
            if (dependency != null && (output = ProjectHelper.resolveDependencyJar(session, dependency)) != null) {
                return output;
            }
        }
        return defaultGamePath;
    }

    private static final Path bruteForceSearch() {
        if (Platform.isWindows()) {
            return bruteForceSearchWindows();
        }
        if (Platform.isLinux()) {
            return bruteForceSearchLinux();
        }
        if (Platform.isMac()) {
            return bruteForceSearchMac();
        }
        return null;
    }

    private static final Path path(Object... options) {
        String string;
        for (Object option : options) {
            if (option == null) {
                continue;
            }
            if (option instanceof Path path) {
                return path;
            } else if (option instanceof File file) {
                return file.toPath();
            }
            string = option.toString();
            if (string.isBlank()) {
                continue;
            }
            return Path.of(string);
        }
        return null;
    }

    private static final Path gameJar(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        return gameJar(Path.of(path));
    }

    private static final Path gameJar(Path path) {
        if (path == null) {
            return null;
        }
        if (!path.getFileName().toString().endsWith(".jar")) {
            path = path.resolve(GAME_JAR_NAME);
        }
        return Files.isRegularFile(path) ? path : null;
    }

    private static final Path bruteForceSearchWindows() {
        Path home = path(System.getProperty("user.home"));
        String drive = System.getenv("SystemDrive");
        Path systemDrive = path(drive == null || drive.endsWith("\\") ? drive : drive + "\\", "C:\\");
        Path appData = path(System.getenv("APPDATA"), home.resolve("AppData/Roaming"));
        Path programData = path(System.getenv("ProgramData"), systemDrive.resolve("ProgramData"));
        Path programFilesX86 = path(System.getenv("ProgramFiles(x86)"), systemDrive.resolve("Program Files (x86)"));

        Path output;
        // Itch
        {
            Path butlerDb = appData.resolve("itch/db/butler.db");
            if (Files.exists(butlerDb)) {
                for (Path gameDir : gameDirsFromItch(butlerDb)) {
                    if ((output = gameJar(gameDir)) != null) {
                        return output;
                    }
                }
            }
        }

        // GOG
        {
            for (String registryKey : new String[] {
                "HKLM\\SOFTWARE\\WOW6432Node\\GOG.com\\Games",
                "HKLM\\SOFTWARE\\GOG.com\\Games"
            }) {
                if ((output = gameJar(gameDirFromGOGRegistry(registryKey))) != null) {
                    return output;
                }
            }
            Path galaxyDb = programData.resolve("GOG.com/Galaxy/storage/galaxy-2.0.db");
            if (Files.exists(galaxyDb)) {
                for (Path gameDir : gameDirsFromGOG(galaxyDb)) {
                    if ((output = gameJar(gameDir)) != null) {
                        return output;
                    }
                }
            }
        }

        // Brute Force search some default directories for the jar
        {
            for (Path path : new Path[] {
                appData.resolve("itch/apps/songs-of-syx"),
                systemDrive.resolve("GOG Games/Songs of Syx"),
                programFilesX86.resolve("GOG Galaxy/Games/Songs of Syx"),
                home.resolve("Games/Songs of Syx")
            }) {
                if ((output = gameJar(path)) != null) {
                    return output;
                }
            }
        }
        return null;
    }

    private static final Path bruteForceSearchLinux() {
        Path opt = path("/opt");
        Path home = path(System.getProperty("user.home"));
        Path config = path(System.getenv("XDG_CONFIG_HOME"), home.resolve(".config"));

        Path output;
        // Itch
        {
            Path butlerDb = config.resolve("itch/db/butler.db");
            if (Files.exists(butlerDb)) {
                for (Path gameDir : gameDirsFromItch(butlerDb)) {
                    if ((output = gameJar(gameDir)) != null) {
                        return output;
                    }
                }
            }
        }

        // Heroic
        {
            for (Path path : new Path[] {
                config.resolve("heroic/gog_store/installed.json"),
                home.resolve(".var/app/com.heroicgameslauncher.hgl/config/heroic/gog_store/installed.json")
            }) {
                for (Path gameDir : gameDirsFromHeroic(path)) {
                    if ((output = gameJar(gameDir)) != null) {
                        return output;
                    }
                }
            }
        }

        // Brute Force search some default directories for the jar
        {
            for (Path path : new Path[] {
                home.resolve("GOG Games/Songs of Syx"),
                home.resolve("Games/Songs of Syx"),
                config.resolve("itch/apps/songs-of-syx"),
                opt.resolve("Songs of Syx")
            }) {
                if ((output = gameJar(path)) != null) {
                    return output;
                }
            }
        }
        return null;
    }

    private static final Path bruteForceSearchMac() {
        Path home = path(System.getProperty("user.home"));
        Path appSupport = path(home.resolve("Library/Application Support"));

        Path output;
        // Itch
        {
            Path butlerDb = appSupport.resolve("itch/db/butler.db");
            if (Files.exists(butlerDb)) {
                for (Path gameDir : gameDirsFromItch(butlerDb)) {
                    if ((output = gameJar(gameDir)) != null) {
                        return output;
                    }
                }
            }
        }

        // GOG
        {
            Path galaxyDb = Path.of("/Users/Shared/GOG.com/Galaxy/Storage/galaxy-2.0.db");
            if (Files.exists(galaxyDb)) {
                for (Path gameDir : gameDirsFromGOG(galaxyDb)) {
                    if ((output = gameJar(gameDir)) != null) {
                        return output;
                    }
                }
            }
        }

        // Brute Force search some default directories for the jar
        {
            for (Path path : new Path[] {
                Path.of("/Applications/Songs of Syx.app/Contents/Resources"),
                home.resolve("Applications/Songs of Syx.app/Contents/Resources"),
                home.resolve("GOG Games/Songs of Syx"),
                home.resolve("Games/Songs of Syx"),
                appSupport.resolve("itch/apps/songs-of-syx")
            }) {
                if ((output = gameJar(path)) != null) {
                    return output;
                }
            }
        }
        return null;
    }

    private static final Path[] gameDirsFromItch(Path butlerDb) {
        try (SQLiteAccessor accessor = new SQLiteAccessor(butlerDb)) {
            return accessor.ctx().select(DSL.field("install.path", String.class), DSL.field("caves.install_folder_name", String.class))
                .from(DSL.table("caves")).join(DSL.table("install_locations").as("install"))
                .on(DSL.field("install.id").eq(DSL.field("caves.install_location_id"))).join(DSL.table("games"))
                .on(DSL.field("games.id").eq(DSL.field("caves.game_id")))
                .where(DSL.lower(DSL.field("games.title", String.class)).contains("songs of syx")).stream()
                .filter(record -> record.value1() != null && record.value2() != null)
                .map(record -> Path.of(record.value1(), record.value2())).toArray(Path[]::new);
        } catch (Exception e) {
            return EMPTY;
        }
    }

    private static final Path[] gameDirsFromGOG(Path galaxyDb) {
        try (SQLiteAccessor accessor = new SQLiteAccessor(galaxyDb)) {
            return accessor.ctx().select(DSL.field("installationPath", String.class))
                .from(DSL.table("InstalledBaseProducts").as("products")).where(DSL.field("productId", Long.class).eq(GOG_PRODUCT_ID))
                .fetchInto(String.class).stream().filter(str -> str != null && !str.isBlank()).map(Path::of).toArray(Path[]::new);
        } catch (Exception e) {
            return EMPTY;
        }
    }

    private static final Path gameDirFromGOGRegistry(String registryKey) {
        registryKey += "\\" + GOG_PRODUCT_ID;
        if (!Advapi32Util.registryValueExists(WinReg.HKEY_LOCAL_MACHINE, registryKey, "path")) {
            return null;
        }
        return Path.of(Advapi32Util.registryGetStringValue(WinReg.HKEY_LOCAL_MACHINE, registryKey, "path"));
    }

    private static final Path[] gameDirsFromHeroic(Path installJson) {
        try {
            JsonArray installed = JsonParser.fromPath(installJson).asJsonObject().getAsArray("installed");
            if (installed == null || installed.isEmpty()) {
                return EMPTY;
            }
            ArrayList<Path> paths = new ArrayList<>();
            for (IJson<?> entryRaw : installed) {
                if (!entryRaw.isObject()) {
                    continue;
                }
                JsonObject entry = entryRaw.asJsonObject();
                if (!entry.has("install_path", JsonType.STRING) || !entry.has("appName", JsonType.STRING)) {
                    continue;
                }
                if (Long.parseLong(entry.getAsString("appName")) == GOG_PRODUCT_ID) {
                    paths.add(Path.of(entry.getAsString("install_path")));
                }
            }
            return paths.toArray(Path[]::new);
        } catch (Throwable e) {
            return EMPTY;
        }
    }

}