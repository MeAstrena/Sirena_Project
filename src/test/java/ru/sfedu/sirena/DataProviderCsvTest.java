package ru.sfedu.sirena;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.Assert;
import org.junit.Test;
import ru.sfedu.sirena.dao.DataProviderCsv;
import ru.sfedu.sirena.model.BaseEntity;
import ru.sfedu.sirena.model.GameMacro;
import ru.sfedu.sirena.model.MacroStep;
import ru.sfedu.sirena.model.Reminder;
import ru.sfedu.sirena.model.VoiceCommand;
import ru.sfedu.sirena.utils.Constants;

import java.io.File;
import java.util.List;
import java.util.Optional;

public class DataProviderCsvTest extends TestBase {
    private static final Logger log = LogManager.getLogger(DataProviderCsvTest.class);

    @Test
    public void testInitDataSourceCreatesDirectory() {
        log.info("Тест: initDataSource создаёт папку data");
        DataProviderCsv provider = new DataProviderCsv();
        provider.initDataSource();
        File parentDir = new File(Constants.CSV_FILE_PATH).getParentFile();
        Assert.assertNotNull(parentDir);
        Assert.assertTrue(parentDir.exists());
    }

    @Test
    public void testSaveVoiceCommandSuccess() {
        log.info("Тест: Успешное сохранение VoiceCommand в CSV");
        DataProviderCsv provider = new DataProviderCsv();
        VoiceCommand cmd = createVoiceCommand();
        cmd.setId(5001L);
        provider.deleteRecord(5001L);

        Assert.assertTrue("Запись должна быть сохранена", provider.saveRecord(cmd));

        Optional<BaseEntity> found = provider.getRecordById(5001L);
        Assert.assertTrue(found.isPresent());
        Assert.assertEquals("Открой браузер", ((VoiceCommand) found.get()).getTriggerPhrase());
        Assert.assertEquals("open_browser", ((VoiceCommand) found.get()).getActionPayload());
        provider.deleteRecord(5001L);
    }

    @Test
    public void testSaveGameMacroSuccess() {
        log.info("Тест: Успешное сохранение GameMacro в CSV");
        DataProviderCsv provider = new DataProviderCsv();
        GameMacro macro = createGameMacro();
        macro.setId(5002L);
        provider.deleteRecord(5002L);

        Assert.assertTrue(provider.saveRecord(macro));

        Optional<BaseEntity> found = provider.getRecordById(5002L);
        Assert.assertTrue(found.isPresent());
        Assert.assertEquals("Быстрый крафт", ((GameMacro) found.get()).getMacroName());
        provider.deleteRecord(5002L);
    }

    @Test
    public void testSaveMacroStepSuccess() {
        log.info("Тест: Успешное сохранение MacroStep в CSV");
        DataProviderCsv provider = new DataProviderCsv();
        MacroStep step = createMacroStep();
        step.setId(5003L);
        provider.deleteRecord(5003L);

        Assert.assertTrue(provider.saveRecord(step));

        Optional<BaseEntity> found = provider.getRecordById(5003L);
        Assert.assertTrue(found.isPresent());
        Assert.assertEquals(Integer.valueOf(1), ((MacroStep) found.get()).getStepOrder());
        Assert.assertEquals("E,CTRL+C", ((MacroStep) found.get()).getKeySequence());
        provider.deleteRecord(5003L);
    }

    @Test
    public void testSaveReminderSuccess() {
        log.info("Тест: Успешное сохранение Reminder в CSV");
        DataProviderCsv provider = new DataProviderCsv();
        Reminder reminder = createReminder();
        reminder.setId(5004L);
        provider.deleteRecord(5004L);

        Assert.assertTrue(provider.saveRecord(reminder));

        Optional<BaseEntity> found = provider.getRecordById(5004L);
        Assert.assertTrue(found.isPresent());
        Assert.assertEquals("Позвонить маме", ((Reminder) found.get()).getTaskText());
        Assert.assertEquals("2026-12-31 18:00", ((Reminder) found.get()).getTriggerTime());
        provider.deleteRecord(5004L);
    }

    @Test
    public void testGetAllRecordsContainsSavedEntity() {
        log.info("Тест: getAllRecords содержит сохранённую запись");
        DataProviderCsv provider = new DataProviderCsv();
        VoiceCommand cmd = createVoiceCommand();
        cmd.setId(5005L);
        provider.deleteRecord(5005L);
        provider.saveRecord(cmd);

        List<BaseEntity> all = provider.getAllRecords();
        Assert.assertNotNull(all);
        Assert.assertTrue(all.stream().anyMatch(e -> Long.valueOf(5005L).equals(e.getId())));
        provider.deleteRecord(5005L);
    }

    @Test
    public void testGetRecordByIdNotFound() {
        log.info("Тест: getRecordById для несуществующего ID");
        DataProviderCsv provider = new DataProviderCsv();
        Optional<BaseEntity> found = provider.getRecordById(999999L);
        Assert.assertFalse(found.isPresent());
    }

    @Test
    public void testDeleteRecordNotFound() {
        log.info("Тест: deleteRecord для несуществующего ID");
        DataProviderCsv provider = new DataProviderCsv();
        Assert.assertFalse(provider.deleteRecord(888888L));
    }

    @Test
    public void testUploadFilePositive() throws SirenaException {
        log.info("Тест: uploadFile с существующим файлом");
        DataProviderCsv provider = new DataProviderCsv();
        provider.uploadFile("pom.xml");
        Assert.assertTrue(true);
    }

    @Test(expected = SirenaException.class)
    public void testUploadFileNegative() throws SirenaException {
        log.info("Тест: uploadFile с несуществующим файлом");
        DataProviderCsv provider = new DataProviderCsv();
        provider.uploadFile("nonexistent_file_404.txt");
    }
}