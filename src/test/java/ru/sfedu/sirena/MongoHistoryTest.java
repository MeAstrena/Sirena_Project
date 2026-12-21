package ru.sfedu.sirena;

import org.junit.Assert;
import org.junit.Test;
import ru.sfedu.sirena.dao.MongoHistoryProvider;
import ru.sfedu.sirena.model.HistoryContent;
import ru.sfedu.sirena.model.VoiceCommand;

import java.util.List;

public class MongoHistoryTest extends TestBase {

    @Test
    public void testJsonConversionAndSave() {
        MongoHistoryProvider provider = new MongoHistoryProvider();
        VoiceCommand cmd = createVoiceCommand();

        String json = provider.objectToJson(cmd);
        Assert.assertTrue(json.contains("triggerPhrase"));

        VoiceCommand restored = provider.jsonToObject(json, VoiceCommand.class);
        Assert.assertEquals(cmd.getTriggerPhrase(), restored.getTriggerPhrase());

        provider.saveHistory(cmd, "testJsonConversionAndSave", "SUCCESS");
        List<HistoryContent> history = provider.getAllHistory();
        Assert.assertFalse(history.isEmpty());
    }
}