package ru.sfedu.sirena;

import org.junit.Assert;
import org.junit.Test;
import ru.sfedu.sirena.dao.DataProviderFactory;
import ru.sfedu.sirena.dao.DataProviderCsv;
import ru.sfedu.sirena.dao.DataProviderJdbc;
import ru.sfedu.sirena.dao.DataProviderXml;

public class DataProviderFactoryTest {

    @Test
    public void testGetCsvProvider() {
        Assert.assertTrue(DataProviderFactory.getProvider("csv") instanceof DataProviderCsv);
    }

    @Test
    public void testGetXmlProvider() {
        Assert.assertTrue(DataProviderFactory.getProvider("xml") instanceof DataProviderXml);
    }

    @Test
    public void testGetJdbcProvider() {
        Assert.assertTrue(DataProviderFactory.getProvider("jdbc") instanceof DataProviderJdbc);
    }

    @Test
    public void testGetDefaultFromConfig() {
        Assert.assertNotNull(DataProviderFactory.getProvider(null));
    }
}