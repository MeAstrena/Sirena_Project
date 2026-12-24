package ru.sfedu.sirena;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import ru.sfedu.sirena.dao.DataProviderCsv;
import ru.sfedu.sirena.dao.DataProviderFactory;
import ru.sfedu.sirena.dao.DataProviderJdbc;
import ru.sfedu.sirena.dao.DataProviderXml;
import ru.sfedu.sirena.utils.ConfigUtils;

import java.io.File;
import java.io.FileWriter;

public class DataProviderFactoryTest {
    private static final Logger log = LogManager.getLogger(DataProviderFactoryTest.class);

    private File tempConfigCsv;
    private File tempConfigXml;
    private File tempConfigJdbc;

    @Before
    public void setUp() throws Exception {
        System.clearProperty(ConfigUtils.CONFIG_SYS_PROP);
        System.setProperty("sirena.jdbc.url", "jdbc:h2:mem:sirena_factory_test;DB_CLOSE_DELAY=-1");

        tempConfigCsv = File.createTempFile("config_csv", ".properties");
        try (FileWriter w = new FileWriter(tempConfigCsv)) {
            w.write("db.path=csv\n");
        }

        tempConfigXml = File.createTempFile("config_xml", ".properties");
        try (FileWriter w = new FileWriter(tempConfigXml)) {
            w.write("db.path=xml\n");
        }

        tempConfigJdbc = File.createTempFile("config_jdbc", ".properties");
        try (FileWriter w = new FileWriter(tempConfigJdbc)) {
            w.write("db.path=jdbc\n");
        }
    }

    @After
    public void tearDown() {
        System.clearProperty(ConfigUtils.CONFIG_SYS_PROP);
        System.clearProperty("sirena.jdbc.url");
        deleteTemp(tempConfigCsv);
        deleteTemp(tempConfigXml);
        deleteTemp(tempConfigJdbc);
    }

    private void deleteTemp(File f) {
        if (f != null && f.exists()) {
            if (!f.delete()) {
                log.warn("Не удалось удалить файл: {}", f.getAbsolutePath());
            }
        }
    }

    @Test
    public void testGetCsvProvider() {
        Assert.assertTrue(DataProviderFactory.getProvider("csv") instanceof DataProviderCsv);
    }

    @Test
    public void testGetCsvProviderUpperCaseAndSpaces() {
        Assert.assertTrue(DataProviderFactory.getProvider("  CSV ") instanceof DataProviderCsv);
    }

    @Test
    public void testGetXmlProvider() {
        Assert.assertTrue(DataProviderFactory.getProvider("xml") instanceof DataProviderXml);
    }

    @Test
    public void testGetXmlProviderUpperCase() {
        Assert.assertTrue(DataProviderFactory.getProvider("XML") instanceof DataProviderXml);
    }

    @Test
    public void testGetJdbcProvider() {
        Assert.assertTrue(DataProviderFactory.getProvider("jdbc") instanceof DataProviderJdbc);
    }

    @Test
    public void testGetJdbcProviderByAliasDb() {
        Assert.assertTrue(DataProviderFactory.getProvider("db") instanceof DataProviderJdbc);
    }

    @Test
    public void testGetJdbcProviderUpperCase() {
        Assert.assertTrue(DataProviderFactory.getProvider("JDBC") instanceof DataProviderJdbc);
    }

    @Test
    public void testUnknownProviderFallsBackToCsv() {
        Assert.assertTrue(DataProviderFactory.getProvider("unknown_provider") instanceof DataProviderCsv);
    }

    @Test
    public void testNullProviderUsesDefaultConfigCsv() {
        System.setProperty(ConfigUtils.CONFIG_SYS_PROP, tempConfigCsv.getAbsolutePath());
        Assert.assertTrue(DataProviderFactory.getProvider(null) instanceof DataProviderCsv);
    }

    @Test
    public void testEmptyProviderUsesDefaultConfigCsv() {
        System.setProperty(ConfigUtils.CONFIG_SYS_PROP, tempConfigCsv.getAbsolutePath());
        Assert.assertTrue(DataProviderFactory.getProvider("   ") instanceof DataProviderCsv);
    }

    @Test
    public void testProviderFromConfigXml() {
        System.setProperty(ConfigUtils.CONFIG_SYS_PROP, tempConfigXml.getAbsolutePath());
        Assert.assertTrue(DataProviderFactory.getProvider(null) instanceof DataProviderXml);
    }

    @Test
    public void testProviderFromConfigJdbc() {
        System.setProperty(ConfigUtils.CONFIG_SYS_PROP, tempConfigJdbc.getAbsolutePath());
        Assert.assertTrue(DataProviderFactory.getProvider(null) instanceof DataProviderJdbc);
    }

    @Test
    public void testMissingConfigFileFallsBackToCsv() {
        System.setProperty(ConfigUtils.CONFIG_SYS_PROP, "nonexistent_config_404.properties");
        Assert.assertTrue(DataProviderFactory.getProvider(null) instanceof DataProviderCsv);
    }
}