package ru.sfedu.sirena;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import ru.sfedu.sirena.dao.DataProviderCsv;
import ru.sfedu.sirena.dao.DataProviderJdbc;
import ru.sfedu.sirena.dao.DataProviderXml;
import ru.sfedu.sirena.model.BaseEntity;
import ru.sfedu.sirena.model.GameMacro;
import ru.sfedu.sirena.model.MacroStep;
import ru.sfedu.sirena.model.Reminder;
import ru.sfedu.sirena.model.VoiceCommand;

import java.util.List;
import java.util.Optional;

public class CrudOperationsTest extends TestBase {
    private static final Logger log = LogManager.getLogger(CrudOperationsTest.class);

    @Before
    public void setUp() {
        System.setProperty("sirena.jdbc.url", "jdbc:h2:mem:sirena_crud_test;DB_CLOSE_DELAY=-1");
    }

    @After
    public void tearDown() {
        System.clearProperty("sirena.jdbc.url");
    }

    @Test
    public void testCsvGetAndDelete() {
        log.info("CSV: позитивный CRUD VoiceCommand");
        DataProviderCsv provider = new DataProviderCsv();
        VoiceCommand cmd = createVoiceCommand();
        cmd.setId(999L);
        provider.deleteRecord(999L);

        Assert.assertTrue(provider.saveRecord(cmd));

        Optional<BaseEntity> found = provider.getRecordById(999L);
        Assert.assertTrue("Команда должна быть найдена", found.isPresent());
        Assert.assertEquals("Открой браузер", ((VoiceCommand) found.get()).getTriggerPhrase());

        Assert.assertTrue("Команда должна удалиться", provider.deleteRecord(999L));
        Assert.assertFalse(provider.getRecordById(999L).isPresent());
    }

    @Test
    public void testCsvSaveAllEntityTypes() {
        log.info("CSV: сохранение разных типов сущностей");
        DataProviderCsv provider = new DataProviderCsv();

        GameMacro macro = createGameMacro();
        macro.setId(1001L);
        provider.deleteRecord(1001L);
        Assert.assertTrue(provider.saveRecord(macro));

        MacroStep step = createMacroStep();
        step.setId(1002L);
        provider.deleteRecord(1002L);
        Assert.assertTrue(provider.saveRecord(step));

        Reminder reminder = createReminder();
        reminder.setId(1003L);
        provider.deleteRecord(1003L);
        Assert.assertTrue(provider.saveRecord(reminder));

        Optional<BaseEntity> foundMacro = provider.getRecordById(1001L);
        Assert.assertTrue(foundMacro.isPresent());
        Assert.assertEquals("Быстрый крафт", ((GameMacro) foundMacro.get()).getMacroName());

        Optional<BaseEntity> foundStep = provider.getRecordById(1002L);
        Assert.assertTrue(foundStep.isPresent());
        Assert.assertEquals(Integer.valueOf(1), ((MacroStep) foundStep.get()).getStepOrder());

        Optional<BaseEntity> foundReminder = provider.getRecordById(1003L);
        Assert.assertTrue(foundReminder.isPresent());
        Assert.assertEquals("Позвонить маме", ((Reminder) foundReminder.get()).getTaskText());

        provider.deleteRecord(1001L);
        provider.deleteRecord(1002L);
        provider.deleteRecord(1003L);
    }

    @Test
    public void testCsvGetAllRecords() {
        log.info("CSV: получение списка всех записей");
        DataProviderCsv provider = new DataProviderCsv();
        VoiceCommand cmd = createVoiceCommand();
        cmd.setId(1004L);
        provider.deleteRecord(1004L);
        provider.saveRecord(cmd);

        List<BaseEntity> all = provider.getAllRecords();
        Assert.assertNotNull(all);
        Assert.assertTrue(all.stream().anyMatch(e -> Long.valueOf(1004L).equals(e.getId())));

        provider.deleteRecord(1004L);
    }

    @Test
    public void testCsvGetNonExistentId() {
        log.info("CSV: негативный сценарий поиска несуществующего ID");
        DataProviderCsv provider = new DataProviderCsv();
        Optional<BaseEntity> found = provider.getRecordById(888888L);
        Assert.assertFalse(found.isPresent());
    }

    @Test
    public void testCsvDeleteNonExistentId() {
        log.info("CSV: негативный сценарий удаления несуществующего ID");
        DataProviderCsv provider = new DataProviderCsv();
        Assert.assertFalse(provider.deleteRecord(777777L));
    }

    @Test
    public void testXmlCrudPositive() {
        log.info("XML: позитивный CRUD");
        DataProviderXml provider = new DataProviderXml();
        VoiceCommand cmd = createVoiceCommand();
        cmd.setId(2001L);
        provider.deleteRecord(2001L);

        Assert.assertTrue(provider.saveRecord(cmd));

        Optional<BaseEntity> found = provider.getRecordById(2001L);
        Assert.assertTrue(found.isPresent());
        Assert.assertEquals("Открой браузер", ((VoiceCommand) found.get()).getTriggerPhrase());

        Assert.assertTrue(provider.deleteRecord(2001L));
        Assert.assertFalse(provider.getRecordById(2001L).isPresent());
    }

    @Test
    public void testXmlGetNonExistentId() {
        log.info("XML: негативный сценарий поиска несуществующего ID");
        DataProviderXml provider = new DataProviderXml();
        Assert.assertFalse(provider.getRecordById(888889L).isPresent());
    }

    @Test
    public void testXmlDeleteNonExistentId() {
        log.info("XML: негативный сценарий удаления несуществующего ID");
        DataProviderXml provider = new DataProviderXml();
        Assert.assertFalse(provider.deleteRecord(777778L));
    }

    @Test
    public void testXmlGetAllRecords() {
        log.info("XML: получение всех записей");
        DataProviderXml provider = new DataProviderXml();
        GameMacro macro = createGameMacro();
        macro.setId(2002L);
        provider.deleteRecord(2002L);
        provider.saveRecord(macro);

        List<BaseEntity> all = provider.getAllRecords();
        Assert.assertTrue(all.stream().anyMatch(e -> Long.valueOf(2002L).equals(e.getId())));
        provider.deleteRecord(2002L);
    }

    @Test
    public void testJdbcCrudPositive() {
        log.info("JDBC: позитивный CRUD");
        DataProviderJdbc provider = new DataProviderJdbc();
        VoiceCommand cmd = createVoiceCommand();
        cmd.setId(3001L);
        provider.deleteRecord(3001L);

        Assert.assertTrue(provider.saveRecord(cmd));

        Optional<BaseEntity> found = provider.getRecordById(3001L);
        Assert.assertTrue(found.isPresent());
        Assert.assertEquals("Открой браузер", ((VoiceCommand) found.get()).getTriggerPhrase());

        Assert.assertTrue(provider.deleteRecord(3001L));
        Assert.assertFalse(provider.getRecordById(3001L).isPresent());
    }

    @Test
    public void testJdbcGetNonExistentId() {
        log.info("JDBC: негативный сценарий поиска несуществующего ID");
        DataProviderJdbc provider = new DataProviderJdbc();
        Assert.assertFalse(provider.getRecordById(888887L).isPresent());
    }

    @Test
    public void testJdbcDeleteNonExistentId() {
        log.info("JDBC: негативный сценарий удаления несуществующего ID");
        DataProviderJdbc provider = new DataProviderJdbc();
        Assert.assertFalse(provider.deleteRecord(777779L));
    }

    @Test
    public void testJdbcGetAllRecords() {
        log.info("JDBC: получение всех записей");
        DataProviderJdbc provider = new DataProviderJdbc();
        Reminder reminder = createReminder();
        reminder.setId(3002L);
        provider.deleteRecord(3002L);
        provider.saveRecord(reminder);

        List<BaseEntity> all = provider.getAllRecords();
        Assert.assertTrue(all.stream().anyMatch(e -> Long.valueOf(3002L).equals(e.getId())));
        provider.deleteRecord(3002L);
    }
}