package ru.sfedu.sirena;

import org.junit.Assert;
import org.junit.Test;
import ru.sfedu.sirena.dao.DataProviderCsv;
import ru.sfedu.sirena.model.BaseEntity;
import ru.sfedu.sirena.model.VoiceCommand;

import java.util.List;
import java.util.Optional;

public class CrudOperationsTest extends TestBase {

    @Test
    public void testGetAndDelete() {
        DataProviderCsv provider = new DataProviderCsv();
        VoiceCommand cmd = createVoiceCommand();
        cmd.setId(999L);

        provider.saveRecord(cmd);

        Optional<BaseEntity> found = provider.getRecordById(999L);
        Assert.assertTrue("Команда должна быть найдена", found.isPresent());
        Assert.assertEquals("Открой браузер", ((VoiceCommand) found.get()).getTriggerPhrase());

        boolean isDeleted = provider.deleteRecord(999L);
        Assert.assertTrue("Команда должна удалиться", isDeleted);

        Assert.assertFalse(provider.getRecordById(999L).isPresent());
    }
}