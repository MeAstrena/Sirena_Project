package ru.sfedu.sirena;

import org.junit.Assert;
import org.junit.Test;
import ru.sfedu.sirena.utils.ConfigUtils;

import java.util.List;
import java.util.Map;

public class ConfigUtilsTest {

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
}