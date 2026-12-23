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

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

@SuppressWarnings("SpellCheckingInspection")
public class SirenaClient {
    private static final Logger log = LogManager.getLogger(SirenaClient.class);
    private final IDataProvider provider;
    private final MongoHistoryProvider historyProvider = new MongoHistoryProvider();
    private final CommandExecutor executor = new CommandExecutor();

    public SirenaClient(String providerType) {
        this.provider = DataProviderFactory.getProvider(providerType);
        log.debug("SirenaClient[0]: starting application.........");
    }

    /**
     * Сохранение голосовой команды.
     * @param phrase фраза-триггер
     * @param action действие
     * @return true при успешном сохранении
     */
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

    /**
     * Сохранение игрового макроса.
     * @param macroName название макроса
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
     * Сохранение напоминания.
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
     * Получение сущности по идентификатору.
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
     * Удаление записи по идентификатору.
     * @param id идентификатор
     * @return true при успешном удалении
     */
    public boolean deleteRecord(Long id) {
        try {
            return provider.deleteRecord(id);
        } catch (Exception e) {
            log.error("Ошибка удаления записи: {}", id, e);
            return false;
        }
    }

    /**
     * Получение всех записей.
     * @return список сущностей
     */
    public List<BaseEntity> getAllRecords() {
        return provider.getAllRecords().stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    /**
     * Поиск голосовой команды по фразе.
     * @param phrase искомая фраза
     * @return Optional с найденной командой
     */
    public Optional<VoiceCommand> findCommandByPhrase(String phrase) {
        if (phrase == null || phrase.trim().isEmpty()) {
            return Optional.empty();
        }
        String normalized = phrase.trim().toLowerCase();
        return provider.getAllRecords().stream()
                .filter(VoiceCommand.class::isInstance)
                .map(VoiceCommand.class::cast)
                .filter(cmd -> cmd.getTriggerPhrase() != null
                        && cmd.getTriggerPhrase().toLowerCase().contains(normalized))
                .findFirst();
    }

    /**
     * Выполнение голосовой команды по фразе.
     * @param phrase распознанная фраза
     * @return true, если команда найдена и выполнена
     */
    public boolean executeVoicePhrase(String phrase) {
        Optional<VoiceCommand> command = findCommandByPhrase(phrase);
        if (command.isPresent()) {
            executor.execute(command.get().getActionPayload());
            historyProvider.saveHistory(command.get(), "executeVoicePhrase", "SUCCESS");
            return true;
        }
        log.warn("Команда '{}' не найдена в базе", phrase);
        return false;
    }

    /**
     * Голосовой цикл прослушивания микрофона.
     */
    public void startVoiceLoop() {
        SpeechRecognizer recognizer = new SpeechRecognizer();
        log.info("SIRENA ассистент запущен. Ожидание голосовой команды...");
        while (!Thread.currentThread().isInterrupted()) {
            String spokenText = recognizer.listenOnce();
            if (spokenText != null && !spokenText.isEmpty()) {
                executeVoicePhrase(spokenText);
            }
        }
    }

    /**
     * Точка входа CLI.
     * @param args аргументы командной строки
     */
    public static void main(String[] args) {
        if (args.length == 0) {
            log.error("Использование: <csv|xml|jdbc> <save|saveMacro|saveReminder|find|delete|list|execute|voice> [data]");
            return;
        }
        String providerType = args[0];
        String operation = args.length > 1 ? args[1] : "";
        SirenaClient client = new SirenaClient(providerType);

        try {
            switch (operation.toLowerCase()) {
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
                    client.getAllRecords();
                    break;
                case "execute":
                    if (args.length >= 3) {
                        client.executeVoicePhrase(args[2]);
                    }
                    break;
                case "voice":
                    client.startVoiceLoop();
                    break;
                default:
                    log.error("Неизвестная операция: {}", operation);
            }
        } catch (Exception e) {
            log.error("Ошибка выполнения CLI", e);
        }
    }
}