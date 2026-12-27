package ru.sfedu.sirena;

import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.sfedu.sirena.dao.DataProviderFactory;
import ru.sfedu.sirena.dao.IDataProvider;
import ru.sfedu.sirena.dao.MongoHistoryProvider;
import ru.sfedu.sirena.dao.DataProviderCsv;
import ru.sfedu.sirena.dao.DataProviderJdbc;
import ru.sfedu.sirena.model.BaseEntity;
import ru.sfedu.sirena.model.GameMacro;
import ru.sfedu.sirena.model.Reminder;
import ru.sfedu.sirena.model.VoiceCommand;
import ru.sfedu.sirena.service.CommandExecutor;
import ru.sfedu.sirena.service.SpeechRecognizer;
import ru.sfedu.sirena.utils.ConfigUtils;

import java.util.ArrayList;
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
    private static final Logger log = LogManager.getLogger(SirenaClient.class);
    private final IDataProvider provider;
    private final MongoHistoryProvider historyProvider = new MongoHistoryProvider();
    private final CommandExecutor executor = new CommandExecutor();
    private List<VoiceCommand> cachedCommands = new ArrayList<>();
    private String lastPhrase;
    private long lastPhraseTime = 0L;
    private boolean requireWakeWord = false;
    private volatile boolean listeningEnabled = true;

    private static final Pattern WAKE_WORD_PATTERN = Pattern.compile(
            "(?:^|\\s)(?:эй\\s+|окей\\s+|ок\\s+)?(?:сирена|сирене|сирен|сирина|сирены|сырена|sirena)(?:\\b|\\s|$)[,.!?\\s]*(.*)"
    );

    public SirenaClient(String providerType) {
        this.provider = DataProviderFactory.getProvider(providerType);
        if (this.provider instanceof DataProviderJdbc) {
            migrateCsvToJdbc();
        }
        refreshCommandCache();
        log.debug("SirenaClient[0]: starting application.........");
    }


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

    private void refreshCommandCache() {
        cachedCommands = provider.getAllRecords().stream()
                .filter(VoiceCommand.class::isInstance)
                .map(VoiceCommand.class::cast)
                .filter(c -> c.getTriggerPhrase() != null)
                .collect(Collectors.toList());
    }

    /**
     * Сохраняет голосовую команду в активный источник данных.
     * @param phrase фраза-триггер
     * @param action полезная нагрузка действия (например open_browser)
     * @return true при успешном сохранении
     */
    public boolean saveCommand(String phrase, String action) {
        try {
            VoiceCommand cmd = new VoiceCommand();
            cmd.setId(System.currentTimeMillis());
            cmd.setTriggerPhrase(phrase);
            cmd.setActionPayload(action);
            boolean saved = provider.saveRecord(cmd);
            if (saved) {
                refreshCommandCache();
            }
            historyProvider.saveHistory(cmd, "saveCommand", saved ? "SUCCESS" : "FAULT");
            return saved;
        } catch (Exception e) {
            log.error("Ошибка при сохранении команды", e);
            return false;
        }
    }

    /**
     * Сохраняет игровой макрос.
     * @param macroName имя макроса
     * @return true при успешном сохранении
     */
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

    /**
     * Сохраняет напоминание.
     * @param text текст напоминания
     * @param time время срабатывания
     * @return true при успешном сохранении
     */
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

    /**
     * Возвращает сущность по идентификатору.
     * @param id идентификатор
     * @return Optional с найденной сущностью
     */
    public Optional<BaseEntity> getRecordById(Long id) {
        try {
            return provider.getRecordById(id);
        } catch (Exception e) {
            log.error("Ошибка поиска по ID: {}", id, e);
            return Optional.empty();
        }
    }

    /**
     * Удаляет запись по идентификатору.
     * @param id идентификатор
     * @return true если запись удалена
     */
    public boolean deleteRecord(Long id) {
        try {
            boolean deleted = provider.deleteRecord(id);
            if (deleted) {
                refreshCommandCache();
            }
            return deleted;
        } catch (Exception e) {
            log.error("Ошибка удаления записи: {}", id, e);
            return false;
        }
    }

    /**
     * Возвращает все записи активного провайдера.
     * @return список сущностей
     */
    public List<BaseEntity> getAllRecords() {
        return provider.getAllRecords().stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    /**
     * Ищет голосовую команду по фразе (точное или частичное совпадение с учётом синонимов через |).
     * @param phrase распознанная фраза
     * @return Optional с найденной командой
     */
    public Optional<VoiceCommand> findCommandByPhrase(String phrase) {
        if (phrase == null || phrase.trim().isEmpty()) {
            return Optional.empty();
        }
        String normalized = phrase.trim().toLowerCase(Locale.ROOT).replace("ё", "е");

        for (VoiceCommand cmd : cachedCommands) {
            if (cmd.getTriggerPhrase() == null) continue;
            for (String alias : cmd.getTriggerPhrase().split("\\|")) {
                String cleanAlias = alias.trim().toLowerCase(Locale.ROOT).replace("ё", "е");
                if (!cleanAlias.isEmpty() && cleanAlias.equals(normalized)) {
                    return Optional.of(cmd);
                }
            }
        }

        Optional<VoiceCommand> best = Optional.empty();
        int bestLen = -1;
        for (VoiceCommand cmd : cachedCommands) {
            if (cmd.getTriggerPhrase() == null) continue;
            for (String alias : cmd.getTriggerPhrase().split("\\|")) {
                String cleanAlias = alias.trim().toLowerCase(Locale.ROOT).replace("ё", "е");
                if (cleanAlias.isEmpty()) continue;
                if (normalized.contains(cleanAlias) && cleanAlias.length() > bestLen) {
                    bestLen = cleanAlias.length();
                    best = Optional.of(cmd);
                }
            }
        }
        return best;
    }

    private String extractCommandAfterWakeWord(String phrase) {
        if (phrase == null) return null;
        String lower = phrase.toLowerCase(Locale.ROOT).replace("ё", "е").trim();
        Matcher m = WAKE_WORD_PATTERN.matcher(lower);
        if (m.find()) {
            return m.group(1).trim();
        }
        return null;
    }

    /**
     * Выполняет действие, соответствующее распознанной фразе.
     * При голосовом режиме требует активационное слово «Сирена».
     * Поддерживает паузу и возобновление прослушивания.
     * @param phrase распознанная фраза
     * @return true если команда найдена и выполнена
     */
    public boolean executeVoicePhrase(String phrase) {
        if (phrase == null || phrase.trim().isEmpty()) {
            return false;
        }
        String normalized = phrase.trim().toLowerCase(Locale.ROOT).replace("ё", "е");

        if (requireWakeWord) {
            String commandPart = extractCommandAfterWakeWord(normalized);
            if (commandPart == null) {
                String matched = findMatchedAlias(normalized);
                if (matched != null) {
                    log.debug("Фраза без активационного слова 'Сирена': {}", matched);
                }
                return false;
            }
            if (commandPart.isEmpty()) {
                log.info("Активационное слово услышано");
                executor.speak("Слушаю");
                return true;
            }
            normalized = commandPart;
        }

        Optional<VoiceCommand> command = findCommandByPhrase(normalized);

        if (!listeningEnabled) {
            if (command.isPresent() && "resume_listening".equalsIgnoreCase(command.get().getActionPayload())) {
                listeningEnabled = true;
                historyProvider.saveHistory(command.get(), "resumeListening", "SUCCESS");
                log.info("Прослушивание возобновлено");
                executor.speak("Слушаю команды");
                return true;
            }
            log.debug("Прослушивание на паузе, игнорирую: {}", phrase);
            return false;
        }

        long now = System.currentTimeMillis();
        if (normalized.equals(lastPhrase) && (now - lastPhraseTime) < 2500L) {
            log.debug("Игнорирую повторное срабатывание фразы '{}'", phrase);
            return false;
        }

        if (command.isPresent()) {
            String payload = command.get().getActionPayload();

            if ("pause_listening".equalsIgnoreCase(payload)) {
                listeningEnabled = false;
                lastPhrase = normalized;
                lastPhraseTime = now;
                historyProvider.saveHistory(command.get(), "pauseListening", "SUCCESS");
                log.info("Прослушивание приостановлено");
                executor.speak("Прослушивание приостановлено. Скажите Сирена слушай, чтобы продолжить");
                return true;
            }

            if ("resume_listening".equalsIgnoreCase(payload)) {
                listeningEnabled = true;
                lastPhrase = normalized;
                lastPhraseTime = now;
                historyProvider.saveHistory(command.get(), "resumeListening", "SUCCESS");
                log.info("Прослушивание уже активно");
                executor.speak("Слушаю команды");
                return true;
            }

            lastPhrase = normalized;
            lastPhraseTime = now;
            historyProvider.saveHistory(command.get(), "executeVoicePhrase", "SUCCESS");

            if ("volume_set:dynamic".equalsIgnoreCase(payload)) {
                Integer volume = extractVolume(normalized);
                if (volume != null) {
                    executor.setVolume(volume);
                } else {
                    executor.speak("Не поняла громкость. Скажите число от 0 до 100");
                }
            } else if ("volume_up".equalsIgnoreCase(payload) || "volume_down".equalsIgnoreCase(payload)) {
                Integer step = extractVolume(normalized);
                int delta = step != null ? step : 10;
                if ("volume_down".equalsIgnoreCase(payload)) {
                    delta = -delta;
                }
                executor.changeVolume(delta);
            } else if ("brightness_set:dynamic".equalsIgnoreCase(payload)) {
                Integer level = extractVolume(normalized);
                if (level != null) {
                    executor.setBrightness(level);
                } else {
                    executor.speak("Не поняла яркость. Скажите число от 0 до 100");
                }
            } else {
                executor.execute(payload);
            }
            return true;
        }

        log.warn("Команда '{}' не найдена в базе", normalized);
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

    /**
     * Запускает бесконечный голосовой цикл прослушивания микрофона
     * с активационным словом «Сирена».
     */
    public void startVoiceLoop() {
        SpeechRecognizer recognizer = new SpeechRecognizer();

        if (cachedCommands.isEmpty()) {
            refreshCommandCache();
        }

        List<String> aliases = cachedCommands.stream()
                .flatMap(c -> Arrays.stream(c.getTriggerPhrase().split("\\|")))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .collect(Collectors.toList());

        recognizer.initGrammar(aliases);
        requireWakeWord = true;
        listeningEnabled = true;
        log.info("Sirena ассистент запущен. Для команд начинайте фразу со слова 'Сирена'");
        log.info("Для паузы: 'Сирена стоп'. Для продолжения: 'Сирена слушай'");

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

    /**
     * Переносит все записи из CSV в H2 (JDBC).
     * @return количество перенесённых записей
     */
    public int migrateCsvToJdbc() {
        try {
            DataProviderCsv csv = new DataProviderCsv();
            csv.initDataSource();
            List<BaseEntity> allCsv = csv.getAllRecords();
            if (allCsv.isEmpty()) {
                return 0;
            }

            IDataProvider jdbc = (this.provider instanceof DataProviderJdbc)
                    ? this.provider
                    : new DataProviderJdbc();

            Set<Long> csvIds = allCsv.stream()
                    .map(BaseEntity::getId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());

            for (BaseEntity dbEntity : jdbc.getAllRecords()) {
                if (dbEntity.getId() != null && !csvIds.contains(dbEntity.getId())) {
                    jdbc.deleteRecord(dbEntity.getId());
                }
            }

            int count = 0;
            for (BaseEntity e : allCsv) {
                if (jdbc.saveRecord(e)) {
                    count++;
                }
            }
            log.info("Синхронизация CSV -> JDBC завершена: {} записей", count);
            return count;
        } catch (Exception e) {
            log.error("Ошибка синхронизации CSV -> JDBC", e);
            return 0;
        }
    }

    private String findMatchedAlias(String phrase) {
        if (phrase == null) return null;
        String normalized = phrase.trim().toLowerCase(Locale.ROOT).replace("ё", "е");
        String best = null;
        int bestLen = -1;
        for (VoiceCommand cmd : cachedCommands) {
            if (cmd.getTriggerPhrase() == null) continue;
            for (String alias : cmd.getTriggerPhrase().split("\\|")) {
                String cleanAlias = alias.trim().toLowerCase(Locale.ROOT).replace("ё", "е");
                if (cleanAlias.isEmpty()) continue;
                if (normalized.contains(cleanAlias) && cleanAlias.length() > bestLen) {
                    bestLen = cleanAlias.length();
                    best = cleanAlias;
                }
            }
        }
        return best;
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
                case "migrate":
                    client.migrateCsvToJdbc();
                    break;
                default:
                    log.error("Неизвестная операция: {}", operation);
            }
        } catch (Exception e) {
            log.error("Ошибка выполнения CLI", e);
        }
    }
}