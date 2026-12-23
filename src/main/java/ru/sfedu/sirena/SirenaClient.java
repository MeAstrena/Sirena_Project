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
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

public class SirenaClient {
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
            executor.execute(command.get().getActionPayload());
            return true;
        }
        log.warn("Команда '{}' не найдена в базе", phrase);
        return false;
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