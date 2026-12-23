package ru.sfedu.sirena;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.Assert;
import org.junit.Test;
import ru.sfedu.sirena.dao.DataProviderXml;
import ru.sfedu.sirena.model.BaseEntity;
import ru.sfedu.sirena.model.GameMacro;
import ru.sfedu.sirena.model.MacroStep;
import ru.sfedu.sirena.model.Reminder;
import ru.sfedu.sirena.model.VoiceCommand;

import java.util.List;
import java.util.Optional;

public class DataProviderXmlTest extends TestBase {
    private static final Logger log = LogManager.getLogger(DataProviderXmlTest.class);

    @Test
    public void testInitDataSource() {
        log.info("XML: инициализация источника данных");
        DataProviderXml provider = new DataProviderXml();
        Assert.assertNotNull(provider);
    }

    @Test
    public void testSaveGameMacroSuccess() {
        log.info("XML: успешное сохранение GameMacro");
        DataProviderXml provider = new DataProviderXml();
        GameMacro macro = createGameMacro();
        macro.setId(6001L);
        provider.deleteRecord(6001L);

        Assert.assertTrue("Макрос должен сохраниться в XML", provider.saveRecord(macro));

        Optional<BaseEntity> found = provider.getRecordById(6001L);
        Assert.assertTrue(found.isPresent());
        Assert.assertEquals("Быстрый крафт", ((GameMacro) found.get()).getMacroName());

        provider.deleteRecord(6001L);
    }

    @Test
    public void testSaveVoiceCommandSuccess() {
        log.info("XML: успешное сохранение VoiceCommand");
        DataProviderXml provider = new DataProviderXml();
        VoiceCommand cmd = createVoiceCommand();
        cmd.setId(6002L);
        provider.deleteRecord(6002L);

        Assert.assertTrue(provider.saveRecord(cmd));

        Optional<BaseEntity> found = provider.getRecordById(6002L);
        Assert.assertTrue(found.isPresent());
        Assert.assertEquals("Открой браузер", ((VoiceCommand) found.get()).getTriggerPhrase());
        Assert.assertEquals("open_browser", ((VoiceCommand) found.get()).getActionPayload());

        provider.deleteRecord(6002L);
    }

    @Test
    public void testSaveMacroStepSuccess() {
        log.info("XML: успешное сохранение MacroStep");
        DataProviderXml provider = new DataProviderXml();
        MacroStep step = createMacroStep();
        step.setId(6003L);
        provider.deleteRecord(6003L);

        Assert.assertTrue(provider.saveRecord(step));

        Optional<BaseEntity> found = provider.getRecordById(6003L);
        Assert.assertTrue(found.isPresent());
        Assert.assertEquals(Integer.valueOf(1), ((MacroStep) found.get()).getStepOrder());
        Assert.assertEquals("E,CTRL+C", ((MacroStep) found.get()).getKeySequence());

        provider.deleteRecord(6003L);
    }

    @Test
    public void testSaveReminderSuccess() {
        log.info("XML: успешное сохранение Reminder");
        DataProviderXml provider = new DataProviderXml();
        Reminder reminder = createReminder();
        reminder.setId(6004L);
        provider.deleteRecord(6004L);

        Assert.assertTrue(provider.saveRecord(reminder));

        Optional<BaseEntity> found = provider.getRecordById(6004L);
        Assert.assertTrue(found.isPresent());
        Assert.assertEquals("Позвонить маме", ((Reminder) found.get()).getTaskText());
        Assert.assertEquals("2026-12-31 18:00", ((Reminder) found.get()).getTriggerTime());

        provider.deleteRecord(6004L);
    }

    @Test
    public void testGetAllRecordsContainsSavedEntity() {
        log.info("XML: getAllRecords содержит сохранённую запись");
        DataProviderXml provider = new DataProviderXml();
        VoiceCommand cmd = createVoiceCommand();
        cmd.setId(6005L);
        provider.deleteRecord(6005L);
        provider.saveRecord(cmd);

        List<BaseEntity> all = provider.getAllRecords();
        Assert.assertNotNull(all);
        Assert.assertTrue(all.stream().anyMatch(e -> Long.valueOf(6005L).equals(e.getId())));

        provider.deleteRecord(6005L);
    }

    @Test
    public void testGetRecordByIdNotFound() {
        log.info("XML: негативный сценарий — поиск несуществующего ID");
        DataProviderXml provider = new DataProviderXml();
        Optional<BaseEntity> found = provider.getRecordById(999666L);
        Assert.assertFalse(found.isPresent());
    }

    @Test
    public void testDeleteRecordNotFound() {
        log.info("XML: негативный сценарий — удаление несуществующего ID");
        DataProviderXml provider = new DataProviderXml();
        Assert.assertFalse(provider.deleteRecord(999555L));
    }

    @Test
    public void testDeleteTwiceSameRecord() {
        log.info("XML: повторное удаление уже удалённой записи");
        DataProviderXml provider = new DataProviderXml();
        VoiceCommand cmd = createVoiceCommand();
        cmd.setId(6006L);
        provider.deleteRecord(6006L);
        provider.saveRecord(cmd);

        Assert.assertTrue(provider.deleteRecord(6006L));
        Assert.assertFalse(provider.deleteRecord(6006L));
    }
}