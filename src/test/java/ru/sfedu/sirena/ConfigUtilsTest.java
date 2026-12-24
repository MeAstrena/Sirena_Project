package ru.sfedu.sirena;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import ru.sfedu.sirena.utils.ConfigUtils;
import ru.sfedu.sirena.utils.Constants;

import java.io.File;
import java.io.FileWriter;
import java.util.List;
import java.util.Map;
import java.util.Properties;

public class ConfigUtilsTest {
    private static final Logger log = LogManager.getLogger(ConfigUtilsTest.class);

    private File tempEmptyYaml;
    private File tempBrokenXml;
    private File tempBadMonths;

    @Before
    public void setUp() throws Exception {
        System.clearProperty(ConfigUtils.CONFIG_SYS_PROP);

        tempEmptyYaml = File.createTempFile("empty", ".yml");
        tempBrokenXml = File.createTempFile("broken", ".xml");
        tempBadMonths = File.createTempFile("bad_months", ".properties");

        try (FileWriter writer = new FileWriter(tempBrokenXml)) {
            writer.write("<config><planets><planet>Земля");
        }

        try (FileWriter writer = new FileWriter(tempBadMonths)) {
            writer.write("months=abc:Январь,1:Февраль,2:Март\n");
            writer.write("planets=Земля,Марс\n");
        }
    }

    @After
    public void tearDown() {
        System.clearProperty(ConfigUtils.CONFIG_SYS_PROP);
        deleteTempFile(tempEmptyYaml);
        deleteTempFile(tempBrokenXml);
        deleteTempFile(tempBadMonths);
    }

    private void deleteTempFile(File file) {
        if (file != null && file.exists()) {
            if (!file.delete()) {
                log.warn("Не удалось удалить временный файл: {}", file.getAbsolutePath());
            }
        }
    }

    @Test
    public void testPropertiesCollections() {
        List<String> planets = ConfigUtils.getPlanetsFromProperties("src/main/resources/environment.properties");
        Map<Integer, String> months = ConfigUtils.getMonthsFromProperties("src/main/resources/environment.properties");
        Assert.assertEquals(4, planets.size());
        Assert.assertTrue(planets.contains("Земля"));
        Assert.assertEquals("Январь", months.get(1));
    }

    @Test
    public void testYamlCollections() {
        List<String> planets = ConfigUtils.getPlanetsFromYaml("src/main/resources/environment.yml");
        Map<Integer, String> months = ConfigUtils.getMonthsFromYaml("src/main/resources/environment.yml");
        Assert.assertEquals(4, planets.size());
        Assert.assertEquals("Март", months.get(3));
    }

    @Test
    public void testXmlCollections() {
        List<String> planets = ConfigUtils.getPlanetsFromXml("src/main/resources/environment.xml");
        Map<Integer, String> months = ConfigUtils.getMonthsFromXml("src/main/resources/environment.xml");
        Assert.assertEquals(4, planets.size());
        Assert.assertEquals("Февраль", months.get(2));
    }

    @Test
    public void testGetConfigPathDefault() {
        String path = ConfigUtils.getConfigPath();
        Assert.assertTrue(path.endsWith(Constants.DEFAULT_CONFIG_PATH));
    }

    @Test
    public void testGetConfigPathFromSystemProperty() {
        String customPath = "custom_config.properties";
        System.setProperty(ConfigUtils.CONFIG_SYS_PROP, customPath);
        Assert.assertEquals(customPath, ConfigUtils.getConfigPath());
    }

    @Test
    public void testLoadPropertiesValid() {
        Properties props = ConfigUtils.loadProperties("src/main/resources/environment.properties");
        Assert.assertFalse(props.isEmpty());
        String dbPath = props.getProperty("db.path");
        Assert.assertNotNull(dbPath);
        Assert.assertTrue(dbPath.equals("csv") || dbPath.equals("xml") || dbPath.equals("jdbc"));
    }

    @Test
    public void testLoadPropertiesMissingFile() {
        Properties props = ConfigUtils.loadProperties("src/main/resources/nonexistent.properties");
        Assert.assertTrue(props.isEmpty());
    }

    @Test
    public void testPlanetsMissingFile() {
        Assert.assertTrue(ConfigUtils.getPlanetsFromProperties("nonexistent.properties").isEmpty());
        Assert.assertTrue(ConfigUtils.getPlanetsFromYaml("nonexistent.yml").isEmpty());
        Assert.assertTrue(ConfigUtils.getPlanetsFromXml("nonexistent.xml").isEmpty());
    }

    @Test
    public void testMonthsMissingFile() {
        Assert.assertTrue(ConfigUtils.getMonthsFromProperties("nonexistent.properties").isEmpty());
        Assert.assertTrue(ConfigUtils.getMonthsFromYaml("nonexistent.yml").isEmpty());
        Assert.assertTrue(ConfigUtils.getMonthsFromXml("nonexistent.xml").isEmpty());
    }

    @Test
    public void testEmptyYamlReturnsEmpty() {
        Assert.assertTrue(ConfigUtils.getPlanetsFromYaml(tempEmptyYaml.getAbsolutePath()).isEmpty());
        Assert.assertTrue(ConfigUtils.getMonthsFromYaml(tempEmptyYaml.getAbsolutePath()).isEmpty());
    }

    @Test
    public void testBrokenXmlReturnsEmpty() {
        Assert.assertTrue(ConfigUtils.getPlanetsFromXml(tempBrokenXml.getAbsolutePath()).isEmpty());
        Assert.assertTrue(ConfigUtils.getMonthsFromXml(tempBrokenXml.getAbsolutePath()).isEmpty());
    }

    @Test
    public void testMalformedMonthsFiltered() {
        Map<Integer, String> months = ConfigUtils.getMonthsFromProperties(tempBadMonths.getAbsolutePath());
        Assert.assertNull(months.get(0));
        Assert.assertEquals("Февраль", months.get(1));
        Assert.assertEquals("Март", months.get(2));
        Assert.assertEquals(2, months.size());
    }

    @Test
    public void testPlanetsFromBadPropertiesStillReadsValid() {
        List<String> planets = ConfigUtils.getPlanetsFromProperties(tempBadMonths.getAbsolutePath());
        Assert.assertEquals(2, planets.size());
        Assert.assertTrue(planets.contains("Земля"));
        Assert.assertTrue(planets.contains("Марс"));
    }
}