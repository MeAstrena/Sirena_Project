package ru.sfedu.sirena;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.Assert;
import org.junit.Test;
import ru.sfedu.sirena.dao.MongoHistoryProvider;
import ru.sfedu.sirena.model.GameMacro;
import ru.sfedu.sirena.model.HistoryContent;
import ru.sfedu.sirena.model.VoiceCommand;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MongoHistoryTest extends TestBase {
    private static final Logger log = LogManager.getLogger(MongoHistoryTest.class);

    @Test
    public void testObjectToJsonValid() {
        log.info("История: позитивный тест сериализации VoiceCommand в JSON");
        MongoHistoryProvider provider = new MongoHistoryProvider();
        VoiceCommand cmd = createVoiceCommand();

        String json = provider.objectToJson(cmd);

        Assert.assertNotNull(json);
        Assert.assertTrue(json.contains("triggerPhrase"));
        Assert.assertTrue(json.contains("Открой браузер"));
        Assert.assertTrue(json.contains("actionPayload"));
    }

    @Test
    public void testJsonToObjectValid() {
        log.info("История: позитивный тест десериализации VoiceCommand из JSON");
        MongoHistoryProvider provider = new MongoHistoryProvider();
        VoiceCommand cmd = createVoiceCommand();

        String json = provider.objectToJson(cmd);
        VoiceCommand restored = provider.jsonToObject(json, VoiceCommand.class);

        Assert.assertNotNull(restored);
        Assert.assertEquals(cmd.getId(), restored.getId());
        Assert.assertEquals(cmd.getTriggerPhrase(), restored.getTriggerPhrase());
        Assert.assertEquals(cmd.getActionPayload(), restored.getActionPayload());
    }

    @Test
    public void testJsonRoundTripGameMacro() {
        log.info("История: позитивный round-trip для GameMacro");
        MongoHistoryProvider provider = new MongoHistoryProvider();
        GameMacro macro = createGameMacro();

        String json = provider.objectToJson(macro);
        GameMacro restored = provider.jsonToObject(json, GameMacro.class);

        Assert.assertEquals("Быстрый крафт", restored.getMacroName());
        Assert.assertEquals(macro.getId(), restored.getId());
    }

    @Test
    public void testJsonArrayToObjectListValid() {
        log.info("История: позитивный тест конвертации списка Map в список VoiceCommand");
        MongoHistoryProvider provider = new MongoHistoryProvider();

        Map<String, Object> raw = new HashMap<>();
        raw.put("id", 1);
        raw.put("triggerPhrase", "Открой браузер");
        raw.put("actionPayload", "open_browser");

        List<VoiceCommand> list = provider.jsonArrayToObjectList(Collections.singletonList(raw), VoiceCommand.class);

        Assert.assertEquals(1, list.size());
        Assert.assertEquals("Открой браузер", list.get(0).getTriggerPhrase());
        Assert.assertEquals("open_browser", list.get(0).getActionPayload());
    }

    @Test
    public void testSaveHistorySuccess() {
        log.info("История: позитивный тест сохранения записи SUCCESS");
        MongoHistoryProvider provider = new MongoHistoryProvider();
        VoiceCommand cmd = createVoiceCommand();
        String methodName = "testSaveHistorySuccess_" + System.currentTimeMillis();

        provider.saveHistory(cmd, methodName, "SUCCESS");
        List<HistoryContent> history = provider.getAllHistory();

        Assert.assertFalse(history.isEmpty());
        boolean found = history.stream()
                .anyMatch(h -> methodName.equals(h.getMethodName())
                        && "SUCCESS".equals(h.getStatus())
                        && "VoiceCommand".equals(h.getClassName())
                        && "system".equals(h.getActor()));
        Assert.assertTrue("Запись истории должна присутствовать", found);
    }

    @Test
    public void testSaveHistoryFaultStatus() {
        log.info("История: позитивный тест сохранения записи FAULT");
        MongoHistoryProvider provider = new MongoHistoryProvider();
        GameMacro macro = createGameMacro();
        String methodName = "testSaveHistoryFault_" + System.currentTimeMillis();

        provider.saveHistory(macro, methodName, "FAULT");
        List<HistoryContent> history = provider.getAllHistory();

        boolean found = history.stream()
                .anyMatch(h -> methodName.equals(h.getMethodName())
                        && "FAULT".equals(h.getStatus())
                        && "GameMacro".equals(h.getClassName()));
        Assert.assertTrue("Запись со статусом FAULT должна присутствовать", found);
    }

    @Test
    public void testGetAllHistoryNotNull() {
        log.info("История: getAllHistory возвращает не null список");
        MongoHistoryProvider provider = new MongoHistoryProvider();
        List<HistoryContent> history = provider.getAllHistory();
        Assert.assertNotNull(history);
    }

    @Test(expected = ClassCastException.class)
    public void testJsonToObjectInvalidJson() {
        log.info("История: негативный тест — некорректный JSON");
        MongoHistoryProvider provider = new MongoHistoryProvider();
        provider.jsonToObject("{not valid json", VoiceCommand.class);
    }

    @Test(expected = ClassCastException.class)
    public void testJsonToObjectNull() {
        log.info("История: негативный тест — null вместо JSON");
        MongoHistoryProvider provider = new MongoHistoryProvider();
        provider.jsonToObject(null, VoiceCommand.class);
    }

    @Test(expected = ClassCastException.class)
    public void testJsonToObjectWrongStructure() {
        log.info("История: негативный тест — массив вместо объекта");
        MongoHistoryProvider provider = new MongoHistoryProvider();
        provider.jsonToObject("[1, 2, 3]", VoiceCommand.class);
    }

    @Test(expected = ClassCastException.class)
    public void testJsonArrayToObjectListWrongFieldType() {
        log.info("История: негативный тест — неверный тип поля id в списке");
        MongoHistoryProvider provider = new MongoHistoryProvider();

        Map<String, Object> badMap = new HashMap<>();
        badMap.put("id", "не_число");
        badMap.put("triggerPhrase", "Тест");
        badMap.put("actionPayload", "test");

        provider.jsonArrayToObjectList(Collections.singletonList(badMap), VoiceCommand.class);
    }

    @Test
    public void testObjectToJsonUserAndHistoryContent() {
        log.info("История: сериализация User и HistoryContent");
        MongoHistoryProvider provider = new MongoHistoryProvider();

        String userJson = provider.objectToJson(createUser());
        Assert.assertTrue(userJson.contains("test_user"));

        HistoryContent content = createHistoryContent();
        String historyJson = provider.objectToJson(content);
        Assert.assertTrue(historyJson.contains("VoiceCommand"));
    }
}