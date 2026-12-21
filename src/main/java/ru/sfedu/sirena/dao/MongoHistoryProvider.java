package ru.sfedu.sirena.dao;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.sfedu.sirena.model.BaseEntity;
import ru.sfedu.sirena.model.HistoryContent;
import ru.sfedu.sirena.utils.Constants;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public class MongoHistoryProvider {
    private static final Logger log = LogManager.getLogger(MongoHistoryProvider.class);
    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());

    /**
     * Конвертация объекта в JSON.
     * @param entity объект
     * @return json-строка
     */
    public String objectToJson(Object entity) {
        try {
            return mapper.writeValueAsString(entity);
        } catch (Exception e) {
            log.error("Ошибка конвертации в JSON", e);
            return "{}";
        }
    }

    /**
     * Обратная конвертация JSON-строки в объект.
     * @param json json-строка
     * @param tClass класс результата
     * @param <T> тип результата
     * @return объект
     */
    public <T> T jsonToObject(String json, Class<T> tClass) {
        try {
            return mapper.readValue(json, tClass);
        } catch (Exception e) {
            log.error("Ошибка конвертации из JSON", e);
            throw new ClassCastException(e.getMessage());
        }
    }

    /**
     * Конвертация списка Map в список объектов.
     * @param map список пар ключ-значение
     * @param tClass целевой класс
     * @param <T> тип элементов
     * @return список объектов
     */
    public <T> List<T> jsonArrayToObjectList(List<Map<String, Object>> map, Class<T> tClass) {
        try {
            return mapper.convertValue(map, new TypeReference<List<T>>() {});
        } catch (Exception e) {
            log.error("Ошибка конвертации списка из JSON", e);
            throw new ClassCastException(e.getMessage());
        }
    }

    /**
     * Сохранение истории изменения объекта.
     * @param entity сущность
     * @param methodName метод
     * @param status статус SUCCESS/FAULT
     */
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
            if (file.getParentFile() != null && !file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }

            String jsonHistory = mapper.writeValueAsString(history) + "\n";
            try (FileWriter writer = new FileWriter(Constants.JSON_HISTORY_PATH, true)) {
                writer.write(jsonHistory);
            }
            log.info("История сохранена: {}", methodName);
        } catch (Exception e) {
            log.error("Ошибка сохранения истории", e);
        }
    }

    /**
     * Чтение всей истории из файла.
     * @return список записей истории
     */
    public List<HistoryContent> getAllHistory() {
        List<HistoryContent> result = new ArrayList<>();
        File file = new File(Constants.JSON_HISTORY_PATH);
        if (!file.exists()) {
            return result;
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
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