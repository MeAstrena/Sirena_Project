package ru.sfedu.sirena;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import ru.sfedu.sirena.dao.DataProviderJdbc;
import ru.sfedu.sirena.model.BaseEntity;
import ru.sfedu.sirena.model.GameMacro;
import ru.sfedu.sirena.model.MacroStep;
import ru.sfedu.sirena.model.Reminder;
import ru.sfedu.sirena.model.VoiceCommand;

import java.util.List;
import java.util.Optional;

public class DataProviderJdbcTest extends TestBase {
    private static final Logger log = LogManager.getLogger(DataProviderJdbcTest.class);

    @Before
    public void setUp() {
        System.setProperty("sirena.jdbc.url", "jdbc:h2:mem:sirena_jdbc_test;DB_CLOSE_DELAY=-1");
    }

    @After
    public void tearDown() {
        System.clearProperty("sirena.jdbc.url");
    }

    @Test
    public void testInitDataSource() {
        log.info("JDBC: инициализация источника данных");
        DataProviderJdbc provider = new DataProviderJdbc();
        Assert.assertNotNull(provider);
    }

    @Test
    public void testJdbcCrudVoiceCommand() {
        log.info("JDBC: полный CRUD для VoiceCommand");
        DataProviderJdbc provider = new DataProviderJdbc();
        VoiceCommand cmd = createVoiceCommand();
        cmd.setId(777L);
        provider.deleteRecord(777L);

        Assert.assertTrue(provider.saveRecord(cmd));

        Optional<BaseEntity> found = provider.getRecordById(777L);
        Assert.assertTrue(found.isPresent());
        Assert.assertEquals("Открой браузер", ((VoiceCommand) found.get()).getTriggerPhrase());
        Assert.assertEquals("open_browser", ((VoiceCommand) found.get()).getActionPayload());

        Assert.assertTrue(provider.deleteRecord(777L));
        Assert.assertFalse(provider.getRecordById(777L).isPresent());
    }

    @Test
    public void testJdbcSaveGameMacro() {
        log.info("JDBC: сохранение GameMacro");
        DataProviderJdbc provider = new DataProviderJdbc();
        GameMacro macro = createGameMacro();
        macro.setId(778L);
        provider.deleteRecord(778L);

        Assert.assertTrue(provider.saveRecord(macro));

        Optional<BaseEntity> found = provider.getRecordById(778L);
        Assert.assertTrue(found.isPresent());
        Assert.assertEquals("Быстрый крафт", ((GameMacro) found.get()).getMacroName());

        provider.deleteRecord(778L);
    }

    @Test
    public void testJdbcSaveMacroStep() {
        log.info("JDBC: сохранение MacroStep");
        DataProviderJdbc provider = new DataProviderJdbc();
        MacroStep step = createMacroStep();
        step.setId(779L);
        provider.deleteRecord(779L);

        Assert.assertTrue(provider.saveRecord(step));

        Optional<BaseEntity> found = provider.getRecordById(779L);
        Assert.assertTrue(found.isPresent());
        Assert.assertEquals(Integer.valueOf(1), ((MacroStep) found.get()).getStepOrder());
        Assert.assertEquals("E,CTRL+C", ((MacroStep) found.get()).getKeySequence());

        provider.deleteRecord(779L);
    }

    @Test
    public void testJdbcSaveReminder() {
        log.info("JDBC: сохранение Reminder");
        DataProviderJdbc provider = new DataProviderJdbc();
        Reminder reminder = createReminder();
        reminder.setId(780L);
        provider.deleteRecord(780L);

        Assert.assertTrue(provider.saveRecord(reminder));

        Optional<BaseEntity> found = provider.getRecordById(780L);
        Assert.assertTrue(found.isPresent());
        Assert.assertEquals("Позвонить маме", ((Reminder) found.get()).getTaskText());
        Assert.assertEquals("2026-12-31 18:00", ((Reminder) found.get()).getTriggerTime());

        provider.deleteRecord(780L);
    }

    @Test
    public void testJdbcUpdateExistingRecord() {
        log.info("JDBC: обновление существующей записи");
        DataProviderJdbc provider = new DataProviderJdbc();
        VoiceCommand cmd = createVoiceCommand();
        cmd.setId(781L);
        cmd.setTriggerPhrase("Первая фраза");
        cmd.setActionPayload("first_action");
        provider.deleteRecord(781L);

        Assert.assertTrue(provider.saveRecord(cmd));

        cmd.setTriggerPhrase("Вторая фраза");
        cmd.setActionPayload("second_action");
        Assert.assertTrue(provider.saveRecord(cmd));

        Optional<BaseEntity> found = provider.getRecordById(781L);
        Assert.assertTrue(found.isPresent());
        Assert.assertEquals("Вторая фраза", ((VoiceCommand) found.get()).getTriggerPhrase());
        Assert.assertEquals("second_action", ((VoiceCommand) found.get()).getActionPayload());

        provider.deleteRecord(781L);
    }

    @Test
    public void testJdbcGetAllRecordsContainsSaved() {
        log.info("JDBC: получение списка всех записей");
        DataProviderJdbc provider = new DataProviderJdbc();
        VoiceCommand cmd = createVoiceCommand();
        cmd.setId(782L);
        provider.deleteRecord(782L);
        provider.saveRecord(cmd);

        List<BaseEntity> all = provider.getAllRecords();
        Assert.assertNotNull(all);
        Assert.assertTrue(all.stream().anyMatch(e -> Long.valueOf(782L).equals(e.getId())));

        provider.deleteRecord(782L);
    }

    @Test
    public void testJdbcGetRecordByIdNotFound() {
        log.info("JDBC: негативный сценарий — поиск несуществующего ID");
        DataProviderJdbc provider = new DataProviderJdbc();
        Optional<BaseEntity> found = provider.getRecordById(999888L);
        Assert.assertFalse(found.isPresent());
    }

    @Test
    public void testJdbcDeleteRecordNotFound() {
        log.info("JDBC: негативный сценарий — удаление несуществующего ID");
        DataProviderJdbc provider = new DataProviderJdbc();
        Assert.assertFalse(provider.deleteRecord(999777L));
    }
}