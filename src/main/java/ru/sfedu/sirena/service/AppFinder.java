package ru.sfedu.sirena.service;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.sfedu.sirena.utils.Constants;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

public class AppFinder {
    private static final Logger log = LogManager.getLogger(AppFinder.class);
    private static final int MAX_SEARCH_DEPTH = 6;

    private static final Map<String, String> KNOWN_EXECUTABLES = Map.of(
            "chrome", "chrome.exe",
            "opera", "opera.exe",
            "edge", "msedge.exe",
            "yandex", "browser.exe",
            "firefox", "firefox.exe",
            "discord", "Discord.exe",
            "telegram", "Telegram.exe",
            "notepad", "notepad.exe"
    );

    public Optional<String> findAndSaveApp(String appAlias) {
        if (appAlias == null || appAlias.trim().isEmpty()) {
            log.warn("Пустой алиас приложения");
            return Optional.empty();
        }

        String alias = appAlias.trim().toLowerCase();
        String exeName = KNOWN_EXECUTABLES.getOrDefault(alias, alias.endsWith(".exe") ? alias : alias + ".exe");

        log.info("Запуск автоматического поиска приложения '{}' ({})...", alias, exeName);
        Optional<String> foundPath = searchOnDisk(exeName);

        foundPath.ifPresent(path -> savePathToConfig("open_" + alias, path));
        return foundPath;
    }

    public Optional<String> searchOnDisk(String exeName) {
        String userHome = System.getProperty("user.home");
        List<File> searchRoots = List.of(
                new File(userHome + "/AppData/Local"),
                new File(userHome + "/AppData/Roaming"),
                new File("C:/Program Files"),
                new File("C:/Program Files (x86)"),
                new File("C:/Windows/System32")
        );

        for (File root : searchRoots) {
            if (!root.exists() || !root.isDirectory()) {
                continue;
            }
            Optional<String> match = scanDirectorySafe(root.toPath(), exeName);
            if (match.isPresent()) {
                log.info("Файл '{}' найден: {}", exeName, match.get());
                return match;
            }
        }

        log.warn("Приложение '{}' не найдено в стандартных директориях", exeName);
        return Optional.empty();
    }

    private Optional<String> scanDirectorySafe(Path startDir, String targetExe) {
        List<String> found = new ArrayList<>();

        try {
            Files.walkFileTree(startDir, EnumSet.noneOf(FileVisitOption.class), MAX_SEARCH_DEPTH, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    String fileName = file.getFileName().toString();
                    String fullPathLower = file.toString().toLowerCase();

                    if (fileName.equalsIgnoreCase(targetExe)
                            && !fullPathLower.contains("uninstall")
                            && !fullPathLower.contains("squirreltemp")) {
                        found.add(file.toAbsolutePath().toString().replace("\\", "/"));
                        return FileVisitResult.TERMINATE;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
            });
        } catch (IOException e) {
            log.debug("Ошибка при сканировании {}: {}", startDir, e.getMessage());
        }

        return found.isEmpty() ? Optional.empty() : Optional.of(found.get(0));
    }

    public Map<String, String> scanAllKnownApps() {
        Map<String, String> discovered = new HashMap<>();
        for (String alias : KNOWN_EXECUTABLES.keySet()) {
            findAndSaveApp(alias).ifPresent(path -> discovered.put(alias, path));
        }
        return discovered;
    }

    public void savePathToConfig(String key, String value) {
        try {
            File configFile = resolveConfigFile();
            String cleanValue = value.replace("\\", "/").trim();
            List<String> lines = new ArrayList<>();
            boolean updated = false;

            if (configFile.exists()) {
                lines = Files.readAllLines(configFile.toPath(), StandardCharsets.UTF_8);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i).trim();
                    if (line.startsWith(key + "=")) {
                        lines.set(i, key + "=" + cleanValue);
                        updated = true;
                        break;
                    }
                }
            }

            if (!updated) {
                lines.add(key + "=" + cleanValue);
            }

            if (configFile.getParentFile() != null) {
                Files.createDirectories(configFile.getParentFile().toPath());
            }
            Files.write(configFile.toPath(), lines, StandardCharsets.UTF_8);
            log.info("Путь сохранён в конфиг: {} = {}", key, cleanValue);
        } catch (Exception e) {
            log.error("Не удалось сохранить путь в конфиг", e);
        }
    }

    private File resolveConfigFile() {
        String sysConfig = System.getProperty(Constants.CONFIG_SYS_PROP);
        if (sysConfig != null && !sysConfig.trim().isEmpty()) {
            return new File(sysConfig);
        }
        File resourceConfig = new File("src/main/resources/" + Constants.DEFAULT_CONFIG_PATH);
        if (resourceConfig.exists()) {
            return resourceConfig;
        }
        return new File(Constants.DEFAULT_CONFIG_PATH);
    }
}