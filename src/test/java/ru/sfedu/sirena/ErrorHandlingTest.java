package ru.sfedu.sirena;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.Assert;
import org.junit.Test;
import ru.sfedu.sirena.dao.DataProviderCsv;

public class ErrorHandlingTest extends TestBase {
    private static final Logger log = LogManager.getLogger(ErrorHandlingTest.class);

    @Test
    public void testUploadValidFile() throws SirenaException {
        log.info("Позитивный тест загрузки файла");
        DataProviderCsv provider = new DataProviderCsv();
        provider.uploadFile("pom.xml");
        Assert.assertTrue(true);
    }

    @Test(expected = SirenaException.class)
    public void checkInvalidFileName() throws SirenaException {
        log.info("Негативный тест: несуществующий файл");
        DataProviderCsv provider = new DataProviderCsv();
        provider.uploadFile("nonexistent_file_404.txt");
    }
}