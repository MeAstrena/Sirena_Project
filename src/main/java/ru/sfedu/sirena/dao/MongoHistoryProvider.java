package ru.sfedu.sirena.dao;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.type.CollectionType;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.sfedu.sirena.model.BaseEntity;
import ru.sfedu.sirena.model.HistoryContent;
import ru.sfedu.sirena.utils.Constants;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public class MongoHistoryProvider {
    private static final Logger log = LogManager.getLogger(MongoHistoryProvider.class);
    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());

    public String objectToJson(Object entity) {
        try {
            return mapper.writeValueAsString(entity);
        } catch (Exception e) {
            log.error("Ошибка конвертации в JSON", e);
            return "{}";
        }
    }

    public <T> T jsonToObject(String json, Class<T> tClass) {
        try {
            return mapper.readValue(json, tClass);
        } catch (Exception e) {
            log.error("Ошибка конвертации из JSON", e);
            throw new ClassCastException(e.getMessage());
        }
    }

    public <T> List<T> jsonArrayToObjectList(List<Map<String, Object>> map, Class<T> tClass) {
        try {
            CollectionType listType = mapper.getTypeFactory()
                    .constructCollectionType(ArrayList.class, tClass);
            return mapper.convertValue(map, listType);
        } catch (Exception e) {
            log.error("Ошибка конвертации списка из JSON", e);
            throw new ClassCastException(e.getMessage());
        }
    }

    public void saveHistory(BaseEntity entity, String methodName, String status) {
        try {
            HistoryContent history = new HistoryContent();
            history.setId(UUID.randomUUID().toString());
            history.setClassName(entity.getClass().getSimpleName());
            history.setCreatedDate(LocalDateTime.now());
            history.setActor(Constants.ACTOR_SYSTEM);
            history.setMethodName(methodName);
            history.setObjectJson(objectToJson(entity));
            history.setStatus(status);

            File file = new File(Constants.JSON_HISTORY_PATH);
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                if (!parent.mkdirs()) {
                    log.warn("Не удалось создать папку для истории: {}", parent);
                }
            }

            String jsonHistory = mapper.writeValueAsString(history) + "\n";
            try (BufferedWriter writer = new BufferedWriter(
                    new OutputStreamWriter(new FileOutputStream(Constants.JSON_HISTORY_PATH, true), StandardCharsets.UTF_8))) {
                writer.write(jsonHistory);
            }
            log.info("История сохранена: {}", methodName);
        } catch (Exception e) {
            log.error("Ошибка сохранения истории", e);
        }
    }

    public List<HistoryContent> getAllHistory() {
        List<HistoryContent> result = new ArrayList<>();
        File file = new File(Constants.JSON_HISTORY_PATH);
        if (!file.exists()) {
            return result;
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            result = reader.lines()
                    .filter(line -> !line.trim().isEmpty())
                    .map(line -> jsonToObject(line, HistoryContent.class))
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.error("Ошибка чтения истории", e);
        }
        return result;
    }
}