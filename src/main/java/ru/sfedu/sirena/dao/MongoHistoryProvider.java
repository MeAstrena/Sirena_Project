package ru.sfedu.sirena.dao;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.type.CollectionType;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.bson.Document;
import ru.sfedu.sirena.model.BaseEntity;
import ru.sfedu.sirena.model.HistoryContent;
import ru.sfedu.sirena.utils.Constants;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public class MongoHistoryProvider {
    private static final Logger log = LogManager.getLogger(MongoHistoryProvider.class);
    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private static final String MONGO_URI = "mongodb://localhost:27017";
    private static final String DB_NAME = "sirena";
    private static final String COLLECTION_NAME = "history";

    private MongoCollection<Document> getCollection() {
        MongoClient client = MongoClients.create(MONGO_URI);
        MongoDatabase db = client.getDatabase(DB_NAME);
        return db.getCollection(COLLECTION_NAME);
    }

    /**
     * Сериализует объект в JSON.
     * @param entity объект
     * @return JSON-строка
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
     * Десериализует JSON в объект указанного класса.
     * @param json JSON-строка
     * @param tClass целевой класс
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
     * Преобразует список Map в список объектов.
     * @param map список Map
     * @param tClass целевой класс
     * @param <T> тип элементов
     * @return список объектов
     */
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

    /**
     * Сохраняет запись истории изменения объекта в MongoDB.
     * @param entity объект
     * @param methodName имя метода
     * @param status SUCCESS или FAULT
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

            Document doc = new Document()
                    .append("id", history.getId())
                    .append("className", history.getClassName())
                    .append("createdDate", Date.from(history.getCreatedDate().toInstant(ZoneOffset.UTC)))
                    .append("actor", history.getActor())
                    .append("methodName", history.getMethodName())
                    .append("objectJson", history.getObjectJson())
                    .append("status", history.getStatus());

            getCollection().insertOne(doc);
            log.info("История сохранена в MongoDB: {}", methodName);
        } catch (Exception e) {
            log.error("Ошибка сохранения истории в MongoDB", e);
        }
    }

    /**
     * Возвращает всю историю из MongoDB.
     * @return список записей истории
     */
    public List<HistoryContent> getAllHistory() {
        List<HistoryContent> result = new ArrayList<>();
        try {
            for (Document doc : getCollection().find()) {
                HistoryContent h = new HistoryContent();
                h.setId(doc.getString("id"));
                h.setClassName(doc.getString("className"));
                Date date = doc.getDate("createdDate");
                if (date != null) {
                    h.setCreatedDate(date.toInstant().atZone(ZoneOffset.UTC).toLocalDateTime());
                }
                h.setActor(doc.getString("actor"));
                h.setMethodName(doc.getString("methodName"));
                h.setObjectJson(doc.getString("objectJson"));
                h.setStatus(doc.getString("status"));
                result.add(h);
            }
        } catch (Exception e) {
            log.error("Ошибка чтения истории из MongoDB", e);
        }
        return result;
    }
}