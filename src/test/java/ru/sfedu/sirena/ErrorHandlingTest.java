package ru.sfedu.sirena;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.Assert;
import org.junit.Test;
import ru.sfedu.sirena.dao.DataProviderCsv;

public class ErrorHandlingTest extends TestBase {
    private static final Logger log = LogManager.getLogger(ErrorHandlingTest.class);

    @Test
    public void testUploadValidFilePom() throws SirenaException {
        log.info("Позитивный тест: загрузка pom.xml");
        DataProviderCsv provider = new DataProviderCsv();
        provider.uploadFile("pom.xml");
        Assert.assertTrue(true);
    }

    @Test
    public void testUploadValidConfigFile() throws SirenaException {
        log.info("Позитивный тест: загрузка environment.properties");
        DataProviderCsv provider = new DataProviderCsv();
        provider.uploadFile("src/main/resources/environment.properties");
        Assert.assertTrue(true);
    }

    @Test(expected = SirenaException.class)
    public void checkInvalidFileName() throws SirenaException {
        log.info("Негативный тест: несуществующий файл");
        DataProviderCsv provider = new DataProviderCsv();
        provider.uploadFile("nonexistent_file_404.txt");
    }

    @Test(expected = SirenaException.class)
    public void testUploadEmptyFileName() throws SirenaException {
        log.info("Негативный тест: пустое имя файла");
        DataProviderCsv provider = new DataProviderCsv();
        provider.uploadFile("");
    }

    @Test(expected = SirenaException.class)
    public void testUploadBlankFileName() throws SirenaException {
        log.info("Негативный тест: имя файла из пробелов");
        DataProviderCsv provider = new DataProviderCsv();
        provider.uploadFile("   ");
    }

    @Test(expected = SirenaException.class)
    public void testUploadNullFileName() throws SirenaException {
        log.info("Негативный тест: null вместо имени файла");
        DataProviderCsv provider = new DataProviderCsv();
        provider.uploadFile(null);
    }

    @Test(expected = SirenaException.class)
    public void testUploadDirectoryAsFile() throws SirenaException {
        log.info("Негативный тест: путь указывает на директорию");
        DataProviderCsv provider = new DataProviderCsv();
        provider.uploadFile("src");
    }

    @Test
    public void testSirenaExceptionMessageAndCause() {
        log.info("Тест: SirenaException сохраняет сообщение и причину");
        Throwable cause = new IllegalArgumentException("причина");
        SirenaException ex = new SirenaException("сообщение", cause);
        Assert.assertEquals("сообщение", ex.getMessage());
        Assert.assertSame(cause, ex.getCause());
    }

    @Test
    public void testSirenaExceptionMessageOnly() {
        log.info("Тест: SirenaException только с сообщением");
        SirenaException ex = new SirenaException("только сообщение");
        Assert.assertEquals("только сообщение", ex.getMessage());
        Assert.assertNull(ex.getCause());
    }
}