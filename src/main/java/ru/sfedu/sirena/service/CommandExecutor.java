package ru.sfedu.sirena.service;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.ptr.IntByReference;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.sfedu.sirena.utils.Constants;
import java.awt.Desktop;
import java.net.URI;
import javax.imageio.ImageIO;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

public class CommandExecutor {
    private static final Logger log = LogManager.getLogger(CommandExecutor.class);
    private final AppFinder appFinder = new AppFinder();

    public void execute(String actionPayload) {
        if (actionPayload == null || actionPayload.isBlank()) {
            log.warn("Передана пустая команда для выполнения");
            return;
        }

        String commandKey = actionPayload.trim().toLowerCase();
        log.info("Выполнение системной команды: {}", commandKey);

        try {
            if (commandKey.equals("screenshot")) {
                takeScreenshot();
                return;
            }

            if (commandKey.startsWith("open_")) {
                handleAppAction(commandKey.substring(5), "open");
                return;
            }

            if (commandKey.startsWith("minimize_")) {
                handleAppAction(commandKey.substring(9), "minimize");
                return;
            }

            if (commandKey.startsWith("close_")) {
                handleAppAction(commandKey.substring(6), "close");
                return;
            }

            log.warn("Команда '{}' не распознана системой", commandKey);
        } catch (Exception e) {
            log.error("Ошибка при выполнении системной команды '{}'", commandKey, e);
        }
    }

    private void handleAppAction(String appAlias, String action) throws Exception {
        String appPath = resolveAppPath(appAlias);
        if (appPath == null || appPath.isBlank()) {
            log.error("Не удалось найти приложение '{}' на компьютере", appAlias);
            return;
        }

        File appFile = new File(appPath);
        String exeName = appFile.getName();
        Set<Long> pids = getRunningPids(exeName);
        boolean running = !pids.isEmpty();

        switch (action) {
            case "open":
                if (running) {
                    changeWindowStateByPids(pids, true);
                    log.info("Приложение '{}' уже запущено — окно развернуто", exeName);
                } else if (appFile.exists()) {
                    new ProcessBuilder(appFile.getAbsolutePath()).start();
                    log.info("Приложение успешно запущено: {}", appPath);
                } else {
                    log.error("Файл приложения не найден по пути: {}", appPath);
                }
                break;

            case "minimize":
                if (running) {
                    changeWindowStateByPids(pids, false);
                    log.info("Приложение '{}' свернуто", exeName);
                } else {
                    log.warn("Приложение '{}' не запущено, сворачивать нечего", exeName);
                }
                break;
            case "open_discord":
                try {
                    // Открываем Discord через его протокол
                    Desktop.getDesktop().browse(new URI("discord://"));
                    log.info("Discord успешно открыт через протокол");
                } catch (Exception ex) {
                    log.error("Не удалось открыть Discord", ex);
                }
                break;
            case "close":
                if (running) {
                    ProcessHandle.allProcesses()
                            .filter(ph -> pids.contains(ph.pid()))
                            .forEach(ProcessHandle::destroy);
                    log.info("Приложение '{}' закрыто", exeName);
                } else {
                    log.warn("Приложение '{}' не запущено", exeName);
                }
                break;
        }
    }

    private String resolveAppPath(String appAlias) {
        String configKey = "open_" + appAlias;
        String appPath = getPathFromConfig(configKey);

        if (appPath != null && !appPath.isBlank() && new File(appPath).exists()) {
            return appPath;
        }

        Optional<String> foundPath = appFinder.findAndSaveApp(appAlias);
        return foundPath.orElse(null);
    }

    private String getPathFromConfig(String key) {
        Properties props = new Properties();
        String externalPath = System.getProperty(Constants.CONFIG_SYS_PROP);

        try {
            if (externalPath != null && !externalPath.isBlank()) {
                try (InputStream is = new FileInputStream(externalPath);
                     InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                    props.load(reader);
                    return props.getProperty(key);
                }
            }

            File srcConfig = new File("src/main/resources/" + Constants.DEFAULT_CONFIG_PATH);
            if (srcConfig.exists()) {
                try (InputStream is = new FileInputStream(srcConfig);
                     InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                    props.load(reader);
                    return props.getProperty(key);
                }
            }

            File localFile = new File(Constants.DEFAULT_CONFIG_PATH);
            if (localFile.exists()) {
                try (InputStream is = new FileInputStream(localFile);
                     InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                    props.load(reader);
                    return props.getProperty(key);
                }
            }

            try (InputStream is = getClass().getClassLoader().getResourceAsStream(Constants.DEFAULT_CONFIG_PATH)) {
                if (is != null) {
                    try (InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                        props.load(reader);
                        return props.getProperty(key);
                    }
                }
            }
        } catch (Exception e) {
            log.error("Ошибка чтения файла конфигурации", e);
        }
        return null;
    }

    private Set<Long> getRunningPids(String exeName) {
        String target = exeName.toLowerCase();
        return ProcessHandle.allProcesses()
                .filter(ph -> {
                    String cmd = ph.info().command().orElse("").toLowerCase();
                    return cmd.endsWith("\\" + target) || cmd.equals(target);
                })
                .map(ProcessHandle::pid)
                .collect(Collectors.toSet());
    }

    private void changeWindowStateByPids(Set<Long> targetPids, boolean restore) {
        User32 user32 = User32.INSTANCE;

        user32.EnumWindows((HWND hWnd, Pointer data) -> {
            IntByReference windowPid = new IntByReference();
            user32.GetWindowThreadProcessId(hWnd, windowPid);

            if (targetPids.contains((long) windowPid.getValue()) && user32.IsWindowVisible(hWnd)) {
                char[] titleBuffer = new char[512];
                user32.GetWindowText(hWnd, titleBuffer, 512);
                String title = Native.toString(titleBuffer);

                if (!title.isBlank()) {
                    if (restore) {
                        user32.ShowWindow(hWnd, User32.SW_RESTORE);
                        user32.SetForegroundWindow(hWnd);
                    } else user32.ShowWindow(hWnd, User32.SW_MINIMIZE);
                }
            }
            return true;
        }, null);
    }

    private void takeScreenshot() throws Exception {
        Robot robot = new Robot();
        BufferedImage screen = robot.createScreenCapture(
                new Rectangle(Toolkit.getDefaultToolkit().getScreenSize())
        );
        File outputFile = new File("screenshot.png");
        ImageIO.write(screen, "png", outputFile);
        log.info("Скриншот сохранен в файл: {}", outputFile.getAbsolutePath());
    }
}
