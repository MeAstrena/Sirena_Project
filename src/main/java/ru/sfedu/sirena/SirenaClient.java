package ru.sfedu.sirena;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.sfedu.sirena.dao.DataProviderFactory;
import ru.sfedu.sirena.dao.IDataProvider;
import ru.sfedu.sirena.dao.MongoHistoryProvider;
import ru.sfedu.sirena.model.BaseEntity;
import ru.sfedu.sirena.model.GameMacro;
import ru.sfedu.sirena.model.Reminder;
import ru.sfedu.sirena.model.VoiceCommand;
import ru.sfedu.sirena.service.CommandExecutor;
import ru.sfedu.sirena.service.SpeechRecognizer;
import ru.sfedu.sirena.utils.ConfigUtils;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class SirenaClient {
    private static void enableUtf8Console() {
        try {
            com.sun.jna.Function setOutput = com.sun.jna.NativeLibrary.getInstance("kernel32")
                    .getFunction("SetConsoleOutputCP");
            com.sun.jna.Function setInput = com.sun.jna.NativeLibrary.getInstance("kernel32")
                    .getFunction("SetConsoleCP");
            setOutput.invoke(int.class, new Object[]{65001});
            setInput.invoke(int.class, new Object[]{65001});
        } catch (Throwable ignored) {
        }
    }
    private static final Logger log = LogManager.getLogger(SirenaClient.class);
    private final IDataProvider provider;
    private final MongoHistoryProvider historyProvider = new MongoHistoryProvider();
    private final CommandExecutor executor = new CommandExecutor();
    private String lastPhrase;
    private long lastPhraseTime = 0L;

    public SirenaClient(String providerType) {
        this.provider = DataProviderFactory.getProvider(providerType);
        log.debug("SirenaClient[0]: starting application.........");
    }

    public boolean saveCommand(String phrase, String action) {
        try {
            VoiceCommand cmd = new VoiceCommand();
            cmd.setId(System.currentTimeMillis());
            cmd.setTriggerPhrase(phrase);
            cmd.setActionPayload(action);
            boolean saved = provider.saveRecord(cmd);
            historyProvider.saveHistory(cmd, "saveCommand", saved ? "SUCCESS" : "FAULT");
            return saved;
        } catch (Exception e) {
            log.error("Ошибка при сохранении команды", e);
            return false;
        }
    }

    public boolean saveMacro(String macroName) {
        try {
            GameMacro macro = new GameMacro();
            macro.setId(System.currentTimeMillis());
            macro.setMacroName(macroName);
            boolean saved = provider.saveRecord(macro);
            historyProvider.saveHistory(macro, "saveMacro", saved ? "SUCCESS" : "FAULT");
            return saved;
        } catch (Exception e) {
            log.error("Ошибка при сохранении макроса", e);
            return false;
        }
    }

    public boolean saveReminder(String text, String time) {
        try {
            Reminder reminder = new Reminder();
            reminder.setId(System.currentTimeMillis());
            reminder.setTaskText(text);
            reminder.setTriggerTime(time);
            boolean saved = provider.saveRecord(reminder);
            historyProvider.saveHistory(reminder, "saveReminder", saved ? "SUCCESS" : "FAULT");
            return saved;
        } catch (Exception e) {
            log.error("Ошибка при сохранении напоминания", e);
            return false;
        }
    }

    public Optional<BaseEntity> getRecordById(Long id) {
        try {
            return provider.getRecordById(id);
        } catch (Exception e) {
            log.error("Ошибка поиска по ID: {}", id, e);
            return Optional.empty();
        }
    }

    public boolean deleteRecord(Long id) {
        try {
            return provider.deleteRecord(id);
        } catch (Exception e) {
            log.error("Ошибка удаления записи: {}", id, e);
            return false;
        }
    }

    public List<BaseEntity> getAllRecords() {
        return provider.getAllRecords().stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    public Optional<VoiceCommand> findCommandByPhrase(String phrase) {
        if (phrase == null || phrase.trim().isEmpty()) {
            return Optional.empty();
        }
        String normalized = phrase.trim().toLowerCase(Locale.ROOT);
        List<VoiceCommand> commands = provider.getAllRecords().stream()
                .filter(VoiceCommand.class::isInstance)
                .map(VoiceCommand.class::cast)
                .collect(Collectors.toList());

        for (VoiceCommand cmd : commands) {
            if (cmd.getTriggerPhrase() == null) continue;
            for (String alias : cmd.getTriggerPhrase().split("\\|")) {
                String cleanAlias = alias.trim().toLowerCase(Locale.ROOT);
                if (!cleanAlias.isEmpty() && cleanAlias.equals(normalized)) {
                    return Optional.of(cmd);
                }
            }
        }

        Optional<VoiceCommand> best = Optional.empty();
        int bestLen = -1;
        for (VoiceCommand cmd : commands) {
            if (cmd.getTriggerPhrase() == null) continue;
            for (String alias : cmd.getTriggerPhrase().split("\\|")) {
                String cleanAlias = alias.trim().toLowerCase(Locale.ROOT);
                if (cleanAlias.isEmpty()) continue;
                if (normalized.contains(cleanAlias) && cleanAlias.length() > bestLen) {
                    bestLen = cleanAlias.length();
                    best = Optional.of(cmd);
                }
            }
        }
        return best;
    }

    public boolean executeVoicePhrase(String phrase) {
        if (phrase == null || phrase.trim().isEmpty()) {
            return false;
        }
        String normalized = phrase.trim().toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        if (normalized.equals(lastPhrase) && (now - lastPhraseTime) < 2500L) {
            log.debug("Игнорирую повторное срабатывание фразы '{}'", phrase);
            return false;
        }
        lastPhrase = normalized;
        lastPhraseTime = now;

        Optional<VoiceCommand> command = findCommandByPhrase(phrase);
        if (command.isPresent()) {
            historyProvider.saveHistory(command.get(), "executeVoicePhrase", "SUCCESS");
            String payload = command.get().getActionPayload();

            if ("volume_set:dynamic".equalsIgnoreCase(payload)) {
                Integer volume = extractVolume(phrase);
                if (volume != null) {
                    executor.setVolume(volume);
                } else {
                    executor.speak("Не поняла громкость. Скажите число от 0 до 100");
                }
            } else if ("volume_up".equalsIgnoreCase(payload) || "volume_down".equalsIgnoreCase(payload)) {
                Integer step = extractVolume(phrase);
                int delta = step != null ? step : 10;
                if ("volume_down".equalsIgnoreCase(payload)) {
                    delta = -delta;
                }
                executor.changeVolume(delta);
            } else {
                executor.execute(payload);
            }
            return true;
        }
        log.warn("Команда '{}' не найдена в базе", phrase);
        return false;
    }

    private Integer extractVolume(String phrase) {
        if (phrase == null) return null;
        String lower = phrase.toLowerCase(Locale.ROOT).replace("ё", "е");

        Matcher m = Pattern.compile("\\b(\\d{1,3})\\b").matcher(lower);
        if (m.find()) {
            int val = Integer.parseInt(m.group(1));
            if (val >= 0 && val <= 100) return val;
        }

        Map<String, Integer> words = new HashMap<>();
        words.put("ноль", 0);
        words.put("один", 1);
        words.put("одна", 1);
        words.put("два", 2);
        words.put("две", 2);
        words.put("три", 3);
        words.put("четыре", 4);
        words.put("пять", 5);
        words.put("шесть", 6);
        words.put("семь", 7);
        words.put("восемь", 8);
        words.put("девять", 9);
        words.put("десять", 10);
        words.put("одиннадцать", 11);
        words.put("двенадцать", 12);
        words.put("тринадцать", 13);
        words.put("четырнадцать", 14);
        words.put("пятнадцать", 15);
        words.put("шестнадцать", 16);
        words.put("семнадцать", 17);
        words.put("восемнадцать", 18);
        words.put("девятнадцать", 19);
        words.put("двадцать", 20);
        words.put("тридцать", 30);
        words.put("сорок", 40);
        words.put("пятьдесят", 50);
        words.put("пятдесят", 50);
        words.put("шестьдесят", 60);
        words.put("шестдесят", 60);
        words.put("семьдесят", 70);
        words.put("семдесят", 70);
        words.put("восемьдесят", 80);
        words.put("восемдесят", 80);
        words.put("девяносто", 90);
        words.put("девяноста", 90);
        words.put("сто", 100);

        String[] tokens = lower.split("[^а-я0-9]+");
        int total = 0;
        boolean found = false;
        for (String t : tokens) {
            if (words.containsKey(t)) {
                total += words.get(t);
                found = true;
            }
        }
        if (found) {
            if (total > 100) total = 100;
            return total;
        }
        return null;
    }

    public void startVoiceLoop() {
        SpeechRecognizer recognizer = new SpeechRecognizer();

        List<String> aliases = provider.getAllRecords().stream()
                .filter(VoiceCommand.class::isInstance)
                .map(VoiceCommand.class::cast)
                .filter(c -> c.getTriggerPhrase() != null)
                .flatMap(c -> Arrays.stream(c.getTriggerPhrase().split("\\|")))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .collect(Collectors.toList());

        recognizer.initGrammar(aliases);
        log.info("Sirena ассистент запущен. Ожидание голосовой команды...");

        try {
            while (!Thread.currentThread().isInterrupted()) {
                while (executor.isSpeaking()) {
                    if (Thread.currentThread().isInterrupted()) {
                        recognizer.closeRecognizer();
                        return;
                    }
                    LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(100));
                }
                LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(300));

                String spokenText = recognizer.listenOnce();
                if (spokenText != null && !spokenText.isEmpty()) {
                    executeVoicePhrase(spokenText);
                }
            }
        } catch (Exception e) {
            log.error("Ошибка голосового цикла", e);
        } finally {
            recognizer.closeRecognizer();
        }
    }

    public static void main(String[] args) {
        enableUtf8Console();
        if (args.length == 0) {
            String providerType = ConfigUtils.loadProperties(ConfigUtils.getConfigPath())
                    .getProperty("db.path", "csv");
            SirenaClient client = new SirenaClient(providerType);
            client.startVoiceLoop();
            return;
        }

        if (args.length == 1 && "voice".equalsIgnoreCase(args[0])) {
            SirenaClient client = new SirenaClient(null);
            client.startVoiceLoop();
            return;
        }

        String providerType = args[0];
        String operation = args.length > 1 ? args[1] : "";
        SirenaClient client = new SirenaClient(providerType);

        if ("voice".equalsIgnoreCase(operation)) {
            client.startVoiceLoop();
            return;
        }

        try {
            switch (operation.toLowerCase(Locale.ROOT)) {
                case "save":
                    if (args.length >= 4) {
                        client.saveCommand(args[2], args[3]);
                    }
                    break;
                case "savemacro":
                    if (args.length >= 3) {
                        client.saveMacro(args[2]);
                    }
                    break;
                case "savereminder":
                    if (args.length >= 4) {
                        client.saveReminder(args[2], args[3]);
                    }
                    break;
                case "find":
                    if (args.length >= 3) {
                        client.getRecordById(Long.parseLong(args[2]));
                    }
                    break;
                case "delete":
                    if (args.length >= 3) {
                        client.deleteRecord(Long.parseLong(args[2]));
                    }
                    break;
                case "list":
                    client.getAllRecords().forEach(e -> log.info("Запись: {}", e));
                    break;
                case "execute":
                    if (args.length >= 3) {
                        client.executeVoicePhrase(args[2]);
                    }
                    break;
                default:
                    log.error("Неизвестная операция: {}", operation);
            }
        } catch (Exception e) {
            log.error("Ошибка выполнения CLI", e);
        }
    }
}