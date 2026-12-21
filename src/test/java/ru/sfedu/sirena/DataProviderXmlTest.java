package ru.sfedu.sirena;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.Assert;
import org.junit.Test;
import ru.sfedu.sirena.dao.DataProviderXml;
import ru.sfedu.sirena.model.GameMacro;

public class DataProviderXmlTest extends TestBase {
    private static final Logger log = LogManager.getLogger(DataProviderXmlTest.class);

    @Test
    public void testSaveXmlSuccess() {
        log.info("Тест: Успешное сохранение в XML");
        DataProviderXml provider = new DataProviderXml();

        GameMacro macro = new GameMacro();
        macro.setId(1L);
        macro.setMacroName("Тестовый макрос");

        boolean isSaved = provider.saveRecord(macro);
        Assert.assertTrue("Макрос должен сохраниться в XML", isSaved);
    }
}