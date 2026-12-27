package ru.sfedu.sirena.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.sfedu.sirena.utils.ConfigUtils;

import java.awt.Desktop;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.ImageIO;

public class CommandExecutor {
    private int lastKnownVolume = -1;
    private int volumeBeforeMute = -1;
    private boolean mutedByAssistant = false;
    private static final Logger log = LogManager.getLogger(CommandExecutor.class);
    private static final String AUDIO_CS =
            "using System;\n" +
                    "using System.Runtime.InteropServices;\n" +
                    "[ComImport, Guid(\"BCDE0395-E52F-467C-8E3D-C4579291692E\")]\n" +
                    "public class MMDeviceEnumeratorComObject { }\n" +
                    "[ComImport, Guid(\"A95664D2-9614-4F35-A746-DE8DB63617E6\"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]\n" +
                    "public interface IMMDeviceEnumerator {\n" +
                    "    int NotImpl1();\n" +
                    "    int GetDefaultAudioEndpoint(int dataFlow, int role, out IMMDevice ppDevice);\n" +
                    "}\n" +
                    "[ComImport, Guid(\"D666063F-1587-4E43-81F1-B948E807363F\"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]\n" +
                    "public interface IMMDevice {\n" +
                    "    int Activate(ref Guid iid, int dwClsCtx, IntPtr pActivationParams, [MarshalAs(UnmanagedType.IUnknown)] out object ppInterface);\n" +
                    "}\n" +
                    "[ComImport, Guid(\"5CDF2C82-841E-4546-9722-0CF74078229A\"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]\n" +
                    "public interface IAudioEndpointVolume {\n" +
                    "    int NotImpl1(); int NotImpl2();\n" +
                    "    int GetChannelCount(out uint pnChannelCount);\n" +
                    "    int SetMasterVolumeLevel(float fLevelDB, ref Guid pguidEventContext);\n" +
                    "    int SetMasterVolumeLevelScalar(float fLevel, ref Guid pguidEventContext);\n" +
                    "    int GetMasterVolumeLevel(out float pfLevelDB);\n" +
                    "    int GetMasterVolumeLevelScalar(out float pfLevel);\n" +
                    "    int SetChannelVolumeLevel(uint nChannel, float fLevelDB, ref Guid pguidEventContext);\n" +
                    "    int SetChannelVolumeLevelScalar(uint nChannel, float fLevel, ref Guid pguidEventContext);\n" +
                    "    int GetChannelVolumeLevel(uint nChannel, out float pfLevelDB);\n" +
                    "    int GetChannelVolumeLevelScalar(uint nChannel, out float pfLevel);\n" +
                    "    int SetMute([MarshalAs(UnmanagedType.Bool)] bool bMute, ref Guid pguidEventContext);\n" +
                    "    int GetMute([MarshalAs(UnmanagedType.Bool)] out bool pbMute);\n" +
                    "}\n" +
                    "public class AudioControl {\n" +
                    "    private static IAudioEndpointVolume GetEndpoint() {\n" +
                    "        IMMDeviceEnumerator enumerator = (IMMDeviceEnumerator)new MMDeviceEnumeratorComObject();\n" +
                    "        IMMDevice device;\n" +
                    "        enumerator.GetDefaultAudioEndpoint(0, 1, out device);\n" +
                    "        Guid iid = typeof(IAudioEndpointVolume).GUID;\n" +
                    "        object obj;\n" +
                    "        device.Activate(ref iid, 23, IntPtr.Zero, out obj);\n" +
                    "        return (IAudioEndpointVolume)obj;\n" +
                    "    }\n" +
                    "    public static void SetVolume(float level) {\n" +
                    "        IAudioEndpointVolume vol = GetEndpoint();\n" +
                    "        Guid empty = Guid.Empty;\n" +
                    "        vol.SetMasterVolumeLevelScalar(level, ref empty);\n" +
                    "    }\n" +
                    "    public static float GetVolume() {\n" +
                    "        IAudioEndpointVolume vol = GetEndpoint();\n" +
                    "        float level;\n" +
                    "        vol.GetMasterVolumeLevelScalar(out level);\n" +
                    "        return level;\n" +
                    "    }\n" +
                    "    public static void SetMute(bool mute) {\n" +
                    "        IAudioEndpointVolume vol = GetEndpoint();\n" +
                    "        Guid empty = Guid.Empty;\n" +
                    "        vol.SetMute(mute, ref empty);\n" +
                    "    }\n" +
                    "}\n";
    private static final DateTimeFormatter SCREENSHOT_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS");
    private final AppFinder appFinder = new AppFinder();
    private final ExecutorService ttsExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sirena-tts");
        t.setDaemon(true);
        return t;
    });
    private final AtomicBoolean speaking = new AtomicBoolean(false);

    /**
     * Проверяет, идёт ли сейчас озвучка.
     * @return true если ассистент говорит
     */
    public boolean isSpeaking() {
        return speaking.get();
    }

    /**
     * Выполняет команду по её текстовому payload.
     * @param actionPayload действие (open_chrome, screenshot, volume_set:50 и т.д.)
     */
    public void execute(String actionPayload) {
        if (actionPayload == null || actionPayload.trim().isEmpty()) {
            log.warn("Пустое действие");
            return;
        }
        String action = actionPayload.trim();
        String lower = action.toLowerCase(Locale.ROOT);
        log.info("Выполнение команды: {}", action);

        try {
            if (lower.startsWith("mode:")) {
                executeMode(action.substring("mode:".length()));
                return;
            }
            if (lower.startsWith("macro:")) {
                pressKeySequence(action.substring("macro:".length()));
                return;
            }
            if (lower.startsWith("game_keys:")) {
                pressKeySequence(action.substring("game_keys:".length()));
                return;
            }
            if (lower.startsWith("launch_game:")) {
                openApplication(action.substring("launch_game:".length()).trim());
                return;
            }
            if (lower.startsWith("create_file:")) {
                createFile(action.substring("create_file:".length()).trim());
                return;
            }
            if (lower.startsWith("create_folder:")) {
                createFolder(action.substring("create_folder:".length()).trim());
                return;
            }
            if (lower.startsWith("delete_file:")) {
                deleteFile(action.substring("delete_file:".length()).trim());
                return;
            }
            if (lower.startsWith("rename_file:")) {
                renameFile(action.substring("rename_file:".length()).trim());
                return;
            }
            if (lower.startsWith("edit_file:")) {
                editFile(action.substring("edit_file:".length()).trim());
                return;
            }
            if (lower.startsWith("search:")) {
                searchInBrowser(action.substring("search:".length()).trim());
                return;
            }
            if (lower.startsWith("open_url:")) {
                openUrl(action.substring("open_url:".length()).trim());
                return;
            }
            if (lower.startsWith("brightness_set:")) {
                setBrightness(parseIntSafe(action.substring("brightness_set:".length())));
                return;
            }
            if (lower.startsWith("volume_set:")) {
                setVolume(parseIntSafe(action.substring("volume_set:".length())));
                return;
            }
            if (lower.startsWith("minimize_")) {
                minimizeApplication(action.substring("minimize_".length()).trim());
                return;
            }
            if (lower.startsWith("close_")) {
                closeApplication(action.substring("close_".length()).trim());
                return;
            }

            switch (lower) {
                case "open_browser":
                    openUrl("https://ya.ru");
                    break;
                case "open_youtube":
                    openUrl("https://www.youtube.com");
                    break;
                case "open_calculator":
                    runCommand(new String[]{"calc"});
                    speak("Калькулятор открыт");
                    break;
                case "screenshot":
                    takeScreenshot();
                    break;
                case "time":
                case "say_time":
                    sayCurrentTime();
                    break;
                case "weather":
                    sayWeather();
                    break;
                case "volume_up":
                    changeVolume(10);
                    break;
                case "volume_down":
                    changeVolume(-10);
                    break;
                case "mute":
                    muteSound();
                    break;
                case "unmute":
                    unmuteSound();
                    break;
                case "brightness_up":
                    adjustBrightness(10);
                    break;
                case "brightness_down":
                    adjustBrightness(-10);
                    break;
                case "play_pause":
                case "pause_video":
                    sendVirtualKey(0xB3, "Пауза или воспроизведение");
                    break;
                case "next_video":
                    switchVideoNext();
                    break;
                case "switch_tab":
                    switchBrowserTab();
                    break;
                case "shutdown_pc":
                    speak("Компьютер будет выключен через десять секунд");
                    runCommand(new String[]{"shutdown", "/s", "/t", "10"});
                    break;
                case "cancel_shutdown":
                    runCommand(new String[]{"shutdown", "/a"});
                    speak("Выключение отменено");
                    break;
                case "minimize":
                    speak("Сворачиваю окна");
                    runPowerShell("(New-Object -ComObject Shell.Application).MinimizeAll()");
                    break;
                case "close":
                    pressKeyCombo(KeyEvent.VK_ALT, KeyEvent.VK_F4);
                    break;
                default:
                    if (lower.startsWith("open_")) {
                        openApplication(action.substring("open_".length()).trim());
                    } else {
                        log.warn("Команда '{}' не распознана системой", actionPayload);
                        speak("Команда не распознана");
                    }
                    break;
            }
        } catch (Exception e) {
            log.error("Ошибка выполнения команды '{}'", actionPayload, e);
        }
    }

    /**
     * Выполняет цепочку команд, разделённых ";".
     * @param chain строка режима
     */
    public void executeMode(String chain) {
        if (chain == null || chain.trim().isEmpty()) return;
        for (String part : chain.split(";")) {
            if (!part.trim().isEmpty()) {
                execute(part.trim());
            }
        }
    }

    /**
     * Открывает приложение: если запущено — разворачивает, иначе запускает.
     * @param alias имя приложения
     */
    public void openApplication(String alias) {
        if (alias == null || alias.trim().isEmpty()) return;

        String cleanAlias = alias.trim().toLowerCase(Locale.ROOT);
        if (cleanAlias.startsWith("open_")) {
            cleanAlias = cleanAlias.substring("open_".length());
        }

        switch (cleanAlias) {
            case "browser":
                openUrl("https://ya.ru");
                speak("Открываю браузер");
                return;
            case "youtube":
                openUrl("https://www.youtube.com");
                speak("Открываю ютуб");
                return;
            case "calculator":
            case "calc":
                runCommand(new String[]{"calc"});
                speak("Калькулятор открыт");
                return;
            case "discord":
            case "дискорд":
            case "скотт":
                restoreOrLaunchProtocol("Discord", "discord://");
                return;
            case "telegram":
            case "телеграм":
                restoreOrLaunchProtocol("Telegram", "tg://");
                return;
            default:
                break;
        }

        String procName = resolveProcessName(cleanAlias);
        Properties props = ConfigUtils.loadProperties(ConfigUtils.getConfigPath());
        String exePath = props.getProperty("open_" + cleanAlias);

        if (exePath == null || exePath.trim().isEmpty()) {
            Optional<String> found = appFinder.findAndSaveApp(cleanAlias);
            if (found.isPresent()) {
                exePath = found.get();
            }
        }

        if (procName != null && isProcessRunning(procName)) {
            if (restoreWindow(procName)) {
                log.info("Окно '{}' развёрнуто", cleanAlias);
                speak("Разворачиваю " + cleanAlias);
                return;
            }
        }

        if (exePath != null && !exePath.trim().isEmpty()) {
            launchPath(exePath);
            log.info("Запущено приложение: {}", cleanAlias);
            speak("Открываю " + cleanAlias);
        } else {
            log.warn("Не удалось найти путь для '{}'", cleanAlias);
            speak("Приложение " + cleanAlias + " не найдено");
        }
    }

    private void restoreOrLaunchProtocol(String processName, String protocolUrl) {
        if (isProcessRunning(processName)) {
            if (restoreWindow(processName)) {
                log.info("Приложение {} развёрнуто из окна", processName);
                speak("Разворачиваю " + processName);
                return;
            }
        }
        openUrl(protocolUrl);
        log.info("Открыто через протокол: {}", protocolUrl);
        speak("Открываю " + processName);
    }

    private boolean isProcessRunning(String processName) {
        String ps = "$p = Get-Process -Name '" + escapePs(processName) +
                "' -ErrorAction SilentlyContinue; if ($p) { Write-Output 'YES' } else { Write-Output 'NO' }";
        String res = runPowerShellWithOutput(ps);
        return res.contains("YES");
    }

    private boolean restoreWindow(String processName) {
        String maximizeLine = "opera".equalsIgnoreCase(processName)
                ? "  [WinApiRestore]::ShowWindowAsync($p.MainWindowHandle, 3) | Out-Null\n"
                : "";
        String ps = "$p = Get-Process -Name '" + escapePs(processName) + "' -ErrorAction SilentlyContinue | " +
                "Where-Object { $_.MainWindowHandle -ne 0 -and $_.MainWindowTitle -ne '' } | " +
                "Sort-Object -Property @{Expression={$_.MainWindowTitle.Length};Descending=$true} | Select-Object -First 1\n" +
                "if (-not $p) { $p = Get-Process -Name '" + escapePs(processName) + "' -ErrorAction SilentlyContinue | " +
                "Where-Object { $_.MainWindowHandle -ne 0 } | Select-Object -First 1 }\n" +
                "if ($p) {\n" +
                "  Add-Type @\"\n" +
                "using System;\n" +
                "using System.Runtime.InteropServices;\n" +
                "public class WinApiRestore {\n" +
                "  [DllImport(\"user32.dll\")] public static extern bool ShowWindowAsync(IntPtr hWnd, int nCmdShow);\n" +
                "  [DllImport(\"user32.dll\")] public static extern bool SetForegroundWindow(IntPtr hWnd);\n" +
                "}\n" +
                "\"@\n" +
                "  [WinApiRestore]::ShowWindowAsync($p.MainWindowHandle, 9) | Out-Null\n" +
                maximizeLine +
                "  [WinApiRestore]::SetForegroundWindow($p.MainWindowHandle) | Out-Null\n" +
                "  Write-Output 'RESTORED'\n" +
                "}\n";
        String res = runPowerShellWithOutput(ps);
        return res.contains("RESTORED");
    }

    private void minimizeApplication(String alias) {
        String processName = resolveProcessName(alias);
        if (processName == null || processName.isEmpty()) {
            log.warn("Неизвестное приложение для сворачивания: {}", alias);
            return;
        }
        String ps = "Add-Type @\"\n" +
                "using System;\n" +
                "using System.Runtime.InteropServices;\n" +
                "public class WinApiMinimize {\n" +
                "  [DllImport(\"user32.dll\")] public static extern bool ShowWindowAsync(IntPtr hWnd, int nCmdShow);\n" +
                "}\n" +
                "\"@\n" +
                "Get-Process -Name '" + escapePs(processName) + "' -ErrorAction SilentlyContinue | " +
                "Where-Object { $_.MainWindowHandle -ne 0 } | " +
                "ForEach-Object { [WinApiMinimize]::ShowWindowAsync($_.MainWindowHandle, 6) | Out-Null }\n";
        runPowerShell(ps);
        log.info("Свернуто приложение: {}", alias);
        speak("Сворачиваю " + alias);
    }

    private void closeApplication(String alias) {
        String processName = resolveProcessName(alias);
        if (processName == null || processName.isEmpty()) {
            log.warn("Неизвестное приложение для закрытия: {}", alias);
            return;
        }
        String ps = "Get-Process -Name '" + escapePs(processName) + "' -ErrorAction SilentlyContinue | " +
                "ForEach-Object { try { $_.CloseMainWindow() | Out-Null } catch {} }\n" +
                "Start-Sleep -Milliseconds 500\n" +
                "Get-Process -Name '" + escapePs(processName) + "' -ErrorAction SilentlyContinue | " +
                "Stop-Process -Force -ErrorAction SilentlyContinue\n";
        runPowerShell(ps);
        log.info("Закрыто приложение: {}", alias);
        speak("Закрываю " + alias);
    }

    private String resolveProcessName(String alias) {
        if (alias == null) return null;
        String a = alias.trim().toLowerCase(Locale.ROOT);
        if (a.startsWith("open_")) a = a.substring(5);
        if (a.startsWith("minimize_")) a = a.substring(9);
        if (a.startsWith("close_")) a = a.substring(6);

        switch (a) {
            case "chrome":
            case "хром":
                return "chrome";
            case "opera":
            case "опера":
                return "opera";
            case "edge":
            case "эдж":
                return "msedge";
            case "yandex":
            case "яндекс":
                return "browser";
            case "firefox":
            case "файрфокс":
                return "firefox";
            case "discord":
            case "дискорд":
            case "скотт":
                return "Discord";
            case "telegram":
            case "телеграм":
                return "Telegram";
            case "notepad":
            case "блокнот":
                return "notepad";
            default:
                return a;
        }
    }

    private void launchPath(String path) {
        try {
            if (path.startsWith("http://") || path.startsWith("https://") || path.contains("://")) {
                openUrl(path);
                return;
            }
            runCommand(new String[]{"cmd", "/c", "start", "", path});
            log.info("Запущено приложение: {}", path);
        } catch (Exception e) {
            log.error("Не удалось запустить: {}", path, e);
        }
    }

    private void createFile(String pathStr) {
        try {
            Path path = Paths.get(pathStr);
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            if (!Files.exists(path)) {
                Files.createFile(path);
            }
            log.info("Файл создан: {}", pathStr);
            speak("Файл создан");
        } catch (Exception e) {
            log.error("Ошибка создания файла: {}", pathStr, e);
        }
    }

    private void createFolder(String pathStr) {
        try {
            Files.createDirectories(Paths.get(pathStr));
            log.info("Папка создана: {}", pathStr);
            speak("Папка создана");
        } catch (Exception e) {
            log.error("Ошибка создания папки: {}", pathStr, e);
        }
    }

    private void deleteFile(String pathStr) {
        try {
            boolean deleted = Files.deleteIfExists(Paths.get(pathStr));
            log.info("Удаление файла {}: {}", pathStr, deleted);
            speak(deleted ? "Файл удалён" : "Файл не найден");
        } catch (Exception e) {
            log.error("Ошибка удаления файла: {}", pathStr, e);
        }
    }

    private void renameFile(String params) {
        try {
            String[] parts = params.split("\\|", 2);
            if (parts.length < 2) {
                log.warn("Для переименования укажите: старое|новое");
                return;
            }
            Files.move(Paths.get(parts[0].trim()), Paths.get(parts[1].trim()), StandardCopyOption.REPLACE_EXISTING);
            log.info("Файл переименован: {} -> {}", parts[0], parts[1]);
            speak("Файл переименован");
        } catch (Exception e) {
            log.error("Ошибка переименования: {}", params, e);
        }
    }

    private void editFile(String params) {
        try {
            String[] parts = params.split("\\|", 2);
            if (parts.length < 2) {
                log.warn("Для записи укажите: путь|текст");
                return;
            }
            Path path = Paths.get(parts[0].trim());
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            Files.writeString(path, parts[1] + System.lineSeparator(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            log.info("Файл отредактирован: {}", path);
            speak("Текст записан в файл");
        } catch (Exception e) {
            log.error("Ошибка редактирования файла: {}", params, e);
        }
    }

    private void searchInBrowser(String query) {
        try {
            String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8);
            openUrl("https://yandex.ru/search/?text=" + encoded);
            speak("Ищу в интернете");
        } catch (Exception e) {
            log.error("Ошибка поиска: {}", query, e);
        }
    }

    /**
     * Открывает URL в браузере по умолчанию или через системный обработчик.
     * @param url адрес
     */
    public void openUrl(String url) {
        if (url == null || url.trim().isEmpty()) return;
        String clean = url.trim();
        try {
            if (clean.startsWith("http://") || clean.startsWith("https://")) {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                    Desktop.getDesktop().browse(new URI(clean));
                    log.info("Открыт URL: {}", clean);
                    return;
                }
            }
            runCommand(new String[]{"cmd", "/c", "start", "", clean});
            log.info("Открыт URL через cmd: {}", clean);
        } catch (Exception e) {
            log.error("Ошибка открытия URL: {}", clean, e);
            try {
                runCommand(new String[]{"rundll32", "url.dll,FileProtocolHandler", clean});
                log.info("Открыт URL через rundll32: {}", clean);
            } catch (Exception ex) {
                log.error("Не удалось открыть URL: {}", clean, ex);
            }
        }
    }

    private void takeScreenshot() {
        try {
            Properties props = ConfigUtils.loadProperties(ConfigUtils.getConfigPath());
            String dirPath = props.getProperty("screenshots.path", "screenshots").trim();
            if (dirPath.isEmpty() || dirPath.contains("?")) {
                dirPath = "screenshots";
            }
            dirPath = dirPath.replace("\\", "/");
            Path dir = Paths.get(dirPath);
            Files.createDirectories(dir);

            String timestamp = LocalDateTime.now().format(SCREENSHOT_FORMAT);
            Path filePath = dir.resolve("screenshot_" + timestamp + ".png");

            Robot robot = new Robot();
            BufferedImage screen = robot.createScreenCapture(
                    new Rectangle(Toolkit.getDefaultToolkit().getScreenSize()));
            ImageIO.write(screen, "png", filePath.toFile());

            log.info("Скриншот сохранён: {}", filePath.toAbsolutePath());
            speak("Скриншот сохранён");
        } catch (Exception e) {
            log.error("Ошибка создания скриншота", e);
        }
    }

    private void sayCurrentTime() {
        String time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
        log.info("Текущее время: {}", time);
        speak("Сейчас " + time);
    }

    private void switchBrowserTab() {
        try {
            Robot robot = new Robot();
            robot.keyPress(KeyEvent.VK_CONTROL);
            robot.keyPress(KeyEvent.VK_TAB);
            robot.keyRelease(KeyEvent.VK_TAB);
            robot.keyRelease(KeyEvent.VK_CONTROL);
            log.info("Переключена вкладка браузера");
        } catch (Exception e) {
            log.error("Ошибка переключения вкладки", e);
        }
    }

    private void switchVideoNext() {
        try {
            Robot robot = new Robot();
            robot.keyPress(KeyEvent.VK_SHIFT);
            robot.keyPress(KeyEvent.VK_N);
            robot.keyRelease(KeyEvent.VK_N);
            robot.keyRelease(KeyEvent.VK_SHIFT);
            log.info("Переключение на следующее видео (Shift+N)");
        } catch (Exception e) {
            log.error("Ошибка переключения видео", e);
        }
    }

    private void pressKeyCombo(int... keyCodes) {
        try {
            Robot robot = new Robot();
            for (int code : keyCodes) {
                robot.keyPress(code);
            }
            for (int i = keyCodes.length - 1; i >= 0; i--) {
                robot.keyRelease(keyCodes[i]);
            }
        } catch (Exception e) {
            log.error("Ошибка эмуляции клавиш", e);
        }
    }

    public void pressKeySequence(String sequence) {
        if (sequence == null || sequence.trim().isEmpty()) return;
        try {
            Robot robot = new Robot();
            for (String token : sequence.split(",")) {
                String trimmed = token.trim();
                if (trimmed.isEmpty()) continue;
                String[] combo = trimmed.split("\\+");
                int[] codes = new int[combo.length];
                for (int i = 0; i < combo.length; i++) {
                    codes[i] = resolveKeyCode(combo[i].trim());
                }
                for (int code : codes) {
                    if (code > 0) robot.keyPress(code);
                }
                for (int i = codes.length - 1; i >= 0; i--) {
                    if (codes[i] > 0) robot.keyRelease(codes[i]);
                }
                Thread.sleep(60);
            }
            log.info("Выполнена последовательность клавиш: {}", sequence);
        } catch (Exception e) {
            log.error("Ошибка выполнения макроса клавиш: {}", sequence, e);
        }
    }

    private int resolveKeyCode(String key) {
        String k = key.toUpperCase(Locale.ROOT);
        switch (k) {
            case "CTRL": return KeyEvent.VK_CONTROL;
            case "ALT": return KeyEvent.VK_ALT;
            case "SHIFT": return KeyEvent.VK_SHIFT;
            case "SPACE": return KeyEvent.VK_SPACE;
            case "ENTER": return KeyEvent.VK_ENTER;
            case "TAB": return KeyEvent.VK_TAB;
            case "ESC":
            case "ESCAPE": return KeyEvent.VK_ESCAPE;
            case "UP": return KeyEvent.VK_UP;
            case "DOWN": return KeyEvent.VK_DOWN;
            case "LEFT": return KeyEvent.VK_LEFT;
            case "RIGHT": return KeyEvent.VK_RIGHT;
            default:
                if (k.length() == 1) {
                    return KeyEvent.getExtendedKeyCodeForChar(k.charAt(0));
                }
                if (k.startsWith("F") && k.length() <= 3) {
                    try {
                        int n = Integer.parseInt(k.substring(1));
                        return KeyEvent.VK_F1 + (n - 1);
                    } catch (Exception ignored) {
                        return -1;
                    }
                }
                return -1;
        }
    }

    private void sendVirtualKey(int vk, String message) {
        String script = "Add-Type -TypeDefinition 'using System; using System.Runtime.InteropServices; " +
                "public class KeySender { [DllImport(\"user32.dll\")] public static extern void keybd_event(byte bVk, byte bScan, uint dwFlags, UIntPtr dwExtraInfo); }'; " +
                "[KeySender]::keybd_event(" + vk + ",0,0,[UIntPtr]::Zero); " +
                "[KeySender]::keybd_event(" + vk + ",0,2,[UIntPtr]::Zero)";
        runPowerShell(script);
        log.info(message);
        speak(message);
    }

    private void runAudioPs(String body) {
        String script = "Add-Type -TypeDefinition @'\n" + AUDIO_CS + "'@\n" + body;
        runPowerShell(script);
    }

    private String runAudioPsOutput(String body) {
        String script = "Add-Type -TypeDefinition @'\n" + AUDIO_CS + "'@\n" + body;
        return runPowerShellWithOutput(script);
    }

    /**
     * Устанавливает громкость точно в процентах.
     * @param level громкость 0..100
     */
    public void setVolume(int level) {
        int clamped = Math.max(0, Math.min(100, level));
        String val = String.format(Locale.ROOT, "%.2f", clamped / 100.0f);
        runAudioPs("[AudioControl]::SetVolume(" + val + ") | Out-Null\n" +
                "[AudioControl]::SetMute($false) | Out-Null\n");
        lastKnownVolume = clamped;
        log.info("Громкость установлена на {}%", clamped);
        speak("Громкость установлена на " + clamped + " процентов");
    }

    /**
     * Изменяет громкость на указанный процент (положительный — вверх, отрицательный — вниз).
     * @param deltaPercent величина изменения
     */
    public void changeVolume(int deltaPercent) {
        if (deltaPercent == 0) return;
        String delta = String.format(Locale.ROOT, "%.2f", deltaPercent / 100.0f);
        String out = runAudioPsOutput(
                "$cur = [AudioControl]::GetVolume()\n" +
                        "$new = [Math]::Max(0.0, [Math]::Min(1.0, $cur + (" + delta + ")))\n" +
                        "[AudioControl]::SetVolume([float]$new) | Out-Null\n" +
                        "[AudioControl]::SetMute($false) | Out-Null\n" +
                        "[Math]::Round($new * 100)\n");
        int result = parseIntSafe(out);
        lastKnownVolume = result;
        String dir = deltaPercent > 0 ? "увеличена" : "уменьшена";
        log.info("Громкость {} до {}%", dir, result);
        speak("Громкость " + result + " процентов");
    }

    private void muteSound() {
        if (!mutedByAssistant) {
            int v;
            if (lastKnownVolume >= 0) {
                v = lastKnownVolume;
            } else {
                String cur = runAudioPsOutput("[Math]::Round([AudioControl]::GetVolume() * 100)");
                v = parseIntSafe(cur);
            }
            volumeBeforeMute = Math.max(0, Math.min(100, v));
            mutedByAssistant = true;
        }
        runAudioPs("[AudioControl]::SetMute($true) | Out-Null");
        log.info("Звук выключен. Сохранённая громкость: {}%", volumeBeforeMute);
        speak("Звук выключен");
    }

    private void unmuteSound() {
        runAudioPs("[AudioControl]::SetMute($false) | Out-Null");

        if (volumeBeforeMute >= 0) {
            String val = String.format(Locale.ROOT, "%.2f", volumeBeforeMute / 100.0f);
            runAudioPs("[AudioControl]::SetVolume(" + val + ") | Out-Null");
            lastKnownVolume = volumeBeforeMute;
            log.info("Звук включён. Громкость восстановлена: {}%", volumeBeforeMute);
        } else {
            log.info("Звук включён");
        }

        mutedByAssistant = false;
        speak("Звук включён");
    }

    private void adjustBrightness(int delta) {
        String getScript = "$ProgressPreference='SilentlyContinue'; " +
                "(Get-WmiObject -Namespace root/WMI -ClassName WmiMonitorBrightness).CurrentBrightness";
        String currentStr = runPowerShellWithOutput(getScript);
        int current = parseIntSafe(currentStr);
        setBrightness(Math.max(0, Math.min(100, current + delta)));
    }

    public void setBrightness(int level) {
        int clamped = Math.max(0, Math.min(100, level));
        String script = "$ProgressPreference='SilentlyContinue'; " +
                "$m = Get-WmiObject -Namespace root/WMI -ClassName WmiMonitorBrightnessMethods; " +
                "$m.WmiSetBrightness(1, " + clamped + ")";
        runPowerShell(script);
        log.info("Яркость установлена на {}%", clamped);
        speak("Яркость " + clamped + " процентов");
    }

    /**
     * Произносит текст вслух через Windows SAPI (асинхронно).
     * @param text текст
     */
    public void speak(String text) {
        if (text == null || text.trim().isEmpty()) return;
        speaking.set(true);
        ttsExecutor.submit(() -> {
            try {
                String escaped = text.replace("'", "''");
                String script = "Add-Type -AssemblyName System.Speech; " +
                        "$s = New-Object System.Speech.Synthesis.SpeechSynthesizer; " +
                        "$s.Speak('" + escaped + "')";
                runPowerShell(script);
            } catch (Exception e) {
                log.error("Ошибка озвучки", e);
            } finally {
                try {
                    Thread.sleep(500);
                } catch (InterruptedException ignored) {
                }
                speaking.set(false);
            }
        });
    }

    private void runCommand(String[] command) {
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.redirectErrorStream(true);
        Process process = null;
        try {
            process = pb.start();
            process.waitFor(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.error("Ошибка запуска процесса", e);
        } finally {
            if (process != null && process.isAlive()) {
                process.destroy();
            }
        }
    }

    private String runPowerShellWithOutput(String script) {
        script = "$ProgressPreference='SilentlyContinue'; " + script;
        Process process = null;
        try {
            String encoded = encodePowerShell(script);
            ProcessBuilder pb = new ProcessBuilder("powershell", "-NoProfile", "-EncodedCommand", encoded);
            pb.redirectErrorStream(true);
            process = pb.start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            process.waitFor(5, TimeUnit.SECONDS);
            return output.trim();
        } catch (Exception e) {
            log.error("Ошибка выполнения PowerShell", e);
            return "";
        } finally {
            if (process != null && process.isAlive()) {
                process.destroy();
            }
        }
    }

    private String runPowerShell(String script) {
        script = "$ProgressPreference='SilentlyContinue'; " + script;
        Process process = null;
        try {
            String encoded = encodePowerShell(script);
            ProcessBuilder pb = new ProcessBuilder("powershell", "-NoProfile", "-EncodedCommand", encoded);
            pb.redirectErrorStream(true);
            process = pb.start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            process.waitFor(10, TimeUnit.SECONDS);
            if (process.exitValue() != 0) {
                log.error("PowerShell exit={} output={}", process.exitValue(), output.trim());
            } else if (!output.trim().isEmpty()) {
                log.debug("PowerShell: {}", output.trim());
            }
            return output;
        } catch (Exception e) {
            log.error("Ошибка выполнения PowerShell", e);
            return "";
        } finally {
            if (process != null && process.isAlive()) process.destroy();
        }
    }

    private String encodePowerShell(String script) {
        byte[] utf16le = script.getBytes(StandardCharsets.UTF_16LE);
        return Base64.getEncoder().encodeToString(utf16le);
    }

    private int parseIntSafe(String str) {
        try {
            return Integer.parseInt(str.trim());
        } catch (Exception e) {
            return 50;
        }
    }

    private String escapePs(String s) {
        return s == null ? "" : s.replace("'", "''");
    }

    private void sayWeather() {
        try {
            Properties props = ConfigUtils.loadProperties(ConfigUtils.getConfigPath());
            String city = props.getProperty("weather.city", "Ростов-на-Дону").trim();
            if (city.isEmpty()) city = "Ростов-на-Дону";

            String yandexUrl;
            if (city.toLowerCase(Locale.ROOT).contains("ростов")) {
                yandexUrl = "https://yandex.ru/pogoda/rostov-na-donu";
            } else {
                yandexUrl = "https://yandex.ru/pogoda/search?request=" + URLEncoder.encode(city, StandardCharsets.UTF_8);
            }
            openUrl(yandexUrl);

            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();

            String geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name="
                    + URLEncoder.encode(city, StandardCharsets.UTF_8)
                    + "&count=1&language=ru&format=json";

            HttpResponse<String> geoResp = client.send(
                    HttpRequest.newBuilder(URI.create(geoUrl)).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            ObjectMapper mapper = new ObjectMapper();
            JsonNode geoRoot = mapper.readTree(geoResp.body());
            JsonNode results = geoRoot.get("results");
            if (results == null || !results.isArray() || results.isEmpty()) {
                speak("Не удалось найти город " + city);
                return;
            }

            JsonNode first = results.get(0);
            double lat = first.get("latitude").asDouble();
            double lon = first.get("longitude").asDouble();
            String resolvedCity = first.has("name") ? first.get("name").asText() : city;

            String weatherUrl = "https://api.open-meteo.com/v1/forecast?latitude=" + lat
                    + "&longitude=" + lon
                    + "&current_weather=true&timezone=auto";

            HttpResponse<String> wResp = client.send(
                    HttpRequest.newBuilder(URI.create(weatherUrl)).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            JsonNode wRoot = mapper.readTree(wResp.body());
            JsonNode cw = wRoot.get("current_weather");
            if (cw == null) {
                speak("Не удалось получить погоду");
                return;
            }

            double temp = cw.get("temperature").asDouble();
            double wind = cw.get("windspeed").asDouble();
            int code = cw.get("weathercode").asInt();

            String desc = describeWeatherCode(code);
            long roundedTemp = Math.round(temp);
            String text = "В городе " + resolvedCity + " сейчас " + roundedTemp
                    + " градусов, " + desc + ", ветер " + Math.round(wind) + " километров в час.";
            log.info("Погода: {}", text);
            speak(text);
        } catch (Exception e) {
            log.error("Ошибка получения погоды", e);
            speak("Не удалось получить данные о погоде");
        }
    }

    private String describeWeatherCode(int code) {
        if (code == 0) return "ясно";
        if (code >= 1 && code <= 3) return "малооблачно";
        if (code == 45 || code == 48) return "туман";
        if (code >= 51 && code <= 57) return "морось";
        if (code >= 61 && code <= 67) return "дождь";
        if (code >= 71 && code <= 77) return "снег";
        if (code >= 80 && code <= 82) return "ливневый дождь";
        if (code >= 85 && code <= 86) return "снегопад";
        if (code >= 95) return "гроза";
        return "облачно";
    }
}