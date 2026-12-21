package ru.sfedu.sirena;

import org.junit.Assert;
import org.junit.Test;
import ru.sfedu.sirena.model.BaseEntity;
import ru.sfedu.sirena.model.VoiceCommand;

import java.util.Optional;

public class SirenaClientTest extends TestBase {

    @Test
    public void testSaveAndFindCommand() {
        SirenaClient client = new SirenaClient("csv");
        Assert.assertTrue(client.saveCommand("Проверка связи", "screenshot"));
        Optional<VoiceCommand> found = client.findCommandByPhrase("Проверка связи");
        Assert.assertTrue(found.isPresent());
        Assert.assertEquals("screenshot", found.get().getActionPayload());
    }

    @Test
    public void testFindNonExistentCommand() {
        SirenaClient client = new SirenaClient("csv");
        Optional<VoiceCommand> found = client.findCommandByPhrase("абракадабра_12345");
        Assert.assertFalse(found.isPresent());
    }

    @Test
    public void testGetByIdNotFound() {
        SirenaClient client = new SirenaClient("csv");
        Optional<BaseEntity> found = client.getRecordById(-999L);
        Assert.assertFalse(found.isPresent());
    }
}