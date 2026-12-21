package ru.sfedu.sirena;

import org.junit.Assert;
import org.junit.Test;
import ru.sfedu.sirena.dao.DataProviderJdbc;
import ru.sfedu.sirena.model.BaseEntity;
import ru.sfedu.sirena.model.VoiceCommand;

import java.util.Optional;

public class DataProviderJdbcTest extends TestBase {

    @Test
    public void testJdbcCrud() {
        DataProviderJdbc provider = new DataProviderJdbc();
        VoiceCommand cmd = createVoiceCommand();
        cmd.setId(777L);

        Assert.assertTrue(provider.saveRecord(cmd));

        Optional<BaseEntity> found = provider.getRecordById(777L);
        Assert.assertTrue(found.isPresent());
        Assert.assertEquals("Открой браузер", ((VoiceCommand) found.get()).getTriggerPhrase());

        Assert.assertTrue(provider.deleteRecord(777L));
        Assert.assertFalse(provider.getRecordById(777L).isPresent());
    }
}