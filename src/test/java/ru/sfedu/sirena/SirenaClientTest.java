package ru.sfedu.sirena;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.Assert;
import org.junit.Test;
import ru.sfedu.sirena.model.BaseEntity;
import ru.sfedu.sirena.model.GameMacro;
import ru.sfedu.sirena.model.Reminder;
import ru.sfedu.sirena.model.VoiceCommand;

import java.util.List;
import java.util.Optional;

public class SirenaClientTest extends TestBase {
    private static final Logger log = LogManager.getLogger(SirenaClientTest.class);

    @Test
    public void testSaveAndFindCommand() {
        log.info("Клиент: позитивный тест сохранения и поиска команды");
        SirenaClient client = new SirenaClient("csv");
        String phrase = "Проверка связи " + System.currentTimeMillis();
        String action = "safe_test_action";

        Assert.assertTrue(client.saveCommand(phrase, action));

        Optional<VoiceCommand> found = client.findCommandByPhrase(phrase);
        Assert.assertTrue(found.isPresent());
        Assert.assertEquals(action, found.get().getActionPayload());

        client.deleteRecord(found.get().getId());
    }

    @Test
    public void testFindCommandCaseInsensitive() {
        log.info("Клиент: поиск команды без учёта регистра");
        SirenaClient client = new SirenaClient("csv");
        String phrase = "Открой Тестовое Приложение " + System.currentTimeMillis();

        Assert.assertTrue(client.saveCommand(phrase, "safe_test_action"));
        Optional<VoiceCommand> found = client.findCommandByPhrase(phrase.toLowerCase());

        Assert.assertTrue(found.isPresent());
        client.deleteRecord(found.get().getId());
    }

    @Test
    public void testSaveMacroPositive() {
        log.info("Клиент: позитивный тест сохранения макроса");
        SirenaClient client = new SirenaClient("csv");
        String macroName = "Тестовый макрос " + System.currentTimeMillis();

        Assert.assertTrue(client.saveMacro(macroName));

        List<BaseEntity> all = client.getAllRecords();
        boolean found = all.stream().anyMatch(e -> e instanceof GameMacro
                && macroName.equals(((GameMacro) e).getMacroName()));
        Assert.assertTrue(found);

        all.stream()
                .filter(GameMacro.class::isInstance)
                .map(GameMacro.class::cast)
                .filter(m -> macroName.equals(m.getMacroName()))
                .forEach(m -> client.deleteRecord(m.getId()));
    }

    @Test
    public void testSaveReminderPositive() {
        log.info("Клиент: позитивный тест сохранения напоминания");
        SirenaClient client = new SirenaClient("csv");
        String task = "Тестовое напоминание " + System.currentTimeMillis();

        Assert.assertTrue(client.saveReminder(task, "2026-12-31 10:00"));

        List<BaseEntity> all = client.getAllRecords();
        boolean found = all.stream().anyMatch(e -> e instanceof Reminder
                && task.equals(((Reminder) e).getTaskText()));
        Assert.assertTrue(found);

        all.stream()
                .filter(Reminder.class::isInstance)
                .map(Reminder.class::cast)
                .filter(r -> task.equals(r.getTaskText()))
                .forEach(r -> client.deleteRecord(r.getId()));
    }

    @Test
    public void testGetAllRecordsNotNull() {
        log.info("Клиент: список записей не null");
        SirenaClient client = new SirenaClient("csv");
        List<BaseEntity> all = client.getAllRecords();
        Assert.assertNotNull(all);
    }

    @Test
    public void testDeleteRecordPositive() {
        log.info("Клиент: позитивный тест удаления записи");
        SirenaClient client = new SirenaClient("csv");
        String phrase = "Удаляемая команда " + System.currentTimeMillis();
        Assert.assertTrue(client.saveCommand(phrase, "safe_test_action"));

        Optional<VoiceCommand> found = client.findCommandByPhrase(phrase);
        Assert.assertTrue(found.isPresent());

        Long id = found.get().getId();
        Assert.assertTrue(client.deleteRecord(id));
        Assert.assertFalse(client.getRecordById(id).isPresent());
    }

    @Test
    public void testExecuteVoicePhraseFoundSafeAction() {
        log.info("Клиент: выполнение найденной фразы с безопасным действием");
        SirenaClient client = new SirenaClient("csv");
        String phrase = "Безопасная команда " + System.currentTimeMillis();
        Assert.assertTrue(client.saveCommand(phrase, "unknown_safe_action"));

        Assert.assertTrue(client.executeVoicePhrase(phrase));

        Optional<VoiceCommand> found = client.findCommandByPhrase(phrase);
        found.ifPresent(cmd -> client.deleteRecord(cmd.getId()));
    }

    @Test
    public void testExecuteVoicePhraseNotFound() {
        log.info("Клиент: негативный тест — выполнение несуществующей фразы");
        SirenaClient client = new SirenaClient("csv");
        Assert.assertFalse(client.executeVoicePhrase("несуществующая_фраза_404_xyz"));
    }

    @Test
    public void testFindNonExistentCommand() {
        log.info("Клиент: негативный тест — поиск несуществующей команды");
        SirenaClient client = new SirenaClient("csv");
        Optional<VoiceCommand> found = client.findCommandByPhrase("абракадабра_12345");
        Assert.assertFalse(found.isPresent());
    }

    @Test
    public void testFindNullAndEmptyPhrase() {
        log.info("Клиент: негативный тест — поиск с null и пустой строкой");
        SirenaClient client = new SirenaClient("csv");
        Assert.assertFalse(client.findCommandByPhrase(null).isPresent());
        Assert.assertFalse(client.findCommandByPhrase("").isPresent());
    }

    @Test
    public void testGetByIdNotFound() {
        log.info("Клиент: негативный тест — получение по несуществующему ID");
        SirenaClient client = new SirenaClient("csv");
        Optional<BaseEntity> found = client.getRecordById(-999L);
        Assert.assertFalse(found.isPresent());
    }

    @Test
    public void testDeleteNonExistentRecord() {
        log.info("Клиент: негативный тест — удаление несуществующего ID");
        SirenaClient client = new SirenaClient("csv");
        Assert.assertFalse(client.deleteRecord(-777777L));
    }

    @Test
    public void testXmlProviderIntegration() {
        log.info("Клиент: работа с XML провайдером");
        SirenaClient client = new SirenaClient("xml");
        String phrase = "XML команда " + System.currentTimeMillis();
        Assert.assertTrue(client.saveCommand(phrase, "safe_test_action"));

        Optional<VoiceCommand> found = client.findCommandByPhrase(phrase);
        Assert.assertTrue(found.isPresent());
        client.deleteRecord(found.get().getId());
    }
}