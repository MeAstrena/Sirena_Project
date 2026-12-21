package ru.sfedu.sirena;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.Assert;
import org.junit.Test;
import ru.sfedu.sirena.dao.DataProviderCsv;
import ru.sfedu.sirena.model.VoiceCommand;

public class DataProviderCsvTest extends TestBase {
    private static final Logger log = LogManager.getLogger(DataProviderCsvTest.class);

    @Test
    public void testSaveRecordSuccess() {
        log.info("Тест: Успешное сохранение в CSV");
        DataProviderCsv provider = new DataProviderCsv();
        VoiceCommand cmd = createVoiceCommand();

        boolean isSaved = provider.saveRecord(cmd);
        Assert.assertTrue("Запись должна быть сохранена", isSaved);
    }
}