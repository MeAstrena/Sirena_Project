package ru.sfedu.sirena.dao;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.sfedu.sirena.model.BaseEntity;
import ru.sfedu.sirena.utils.Constants;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class DataProviderJdbc implements IDataProvider {
    private static final Logger log = LogManager.getLogger(DataProviderJdbc.class);
    private final ObjectMapper mapper = new ObjectMapper();
    private final String jdbcUrl;
    private final String jdbcUser;
    private final String jdbcPassword;

    static {
        try {
            Class.forName("org.h2.Driver");
        } catch (ClassNotFoundException e) {
            log.error("Драйвер H2 не найден", e);
        }
    }

    public DataProviderJdbc() {
        this(System.getProperty("sirena.jdbc.url", Constants.JDBC_URL),
                Constants.JDBC_USER,
                Constants.JDBC_PASSWORD);
    }

    public DataProviderJdbc(String jdbcUrl) {
        this(jdbcUrl, Constants.JDBC_USER, Constants.JDBC_PASSWORD);
    }

    public DataProviderJdbc(String jdbcUrl, String jdbcUser, String jdbcPassword) {
        this.jdbcUrl = jdbcUrl;
        this.jdbcUser = jdbcUser;
        this.jdbcPassword = jdbcPassword;
        initDataSource();
    }

    @Override
    public void initDataSource() {
        try (Connection conn = DriverManager.getConnection(jdbcUrl, jdbcUser, jdbcPassword);
             Statement st = conn.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS entities (" +
                    "id BIGINT PRIMARY KEY, " +
                    "entity_type VARCHAR(100), " +
                    "payload VARCHAR(4000))");
        } catch (SQLException e) {
            log.error("Ошибка инициализации JDBC", e);
        }
    }

    @Override
    public boolean saveRecord(BaseEntity entity) {
        String updateSql = "UPDATE entities SET entity_type = ?, payload = ? WHERE id = ?";
        String insertSql = "INSERT INTO entities (id, entity_type, payload) VALUES (?, ?, ?)";
        try (Connection conn = DriverManager.getConnection(jdbcUrl, jdbcUser, jdbcPassword)) {
            String type = entity.getClass().getSimpleName();
            String payload = mapper.writeValueAsString(entity);

            try (PreparedStatement psUpdate = conn.prepareStatement(updateSql)) {
                psUpdate.setString(1, type);
                psUpdate.setString(2, payload);
                psUpdate.setLong(3, entity.getId());
                if (psUpdate.executeUpdate() > 0) {
                    return true;
                }
            }

            try (PreparedStatement psInsert = conn.prepareStatement(insertSql)) {
                psInsert.setLong(1, entity.getId());
                psInsert.setString(2, type);
                psInsert.setString(3, payload);
                psInsert.executeUpdate();
                return true;
            }
        } catch (Exception e) {
            log.error("Ошибка сохранения в JDBC", e);
            return false;
        }
    }

    @Override
    public boolean deleteRecord(Long id) {
        String sql = "DELETE FROM entities WHERE id = ?";
        try (Connection conn = DriverManager.getConnection(jdbcUrl, jdbcUser, jdbcPassword);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            log.error("Ошибка удаления JDBC", e);
            return false;
        }
    }

    @Override
    public Optional<BaseEntity> getRecordById(Long id) {
        String sql = "SELECT entity_type, payload FROM entities WHERE id = ?";
        try (Connection conn = DriverManager.getConnection(jdbcUrl, jdbcUser, jdbcPassword);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String type = rs.getString("entity_type");
                    String json = rs.getString("payload");
                    Class<? extends BaseEntity> clazz = resolveClass(type);
                    if (clazz != null) {
                        return Optional.of(mapper.readValue(json, clazz));
                    }
                }
            }
        } catch (Exception e) {
            log.error("Ошибка чтения JDBC", e);
        }
        return Optional.empty();
    }

    @Override
    public List<BaseEntity> getAllRecords() {
        List<BaseEntity> list = new ArrayList<>();
        String sql = "SELECT entity_type, payload FROM entities";
        try (Connection conn = DriverManager.getConnection(jdbcUrl, jdbcUser, jdbcPassword);
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                String type = rs.getString("entity_type");
                String json = rs.getString("payload");
                Class<? extends BaseEntity> clazz = resolveClass(type);
                if (clazz != null) {
                    list.add(mapper.readValue(json, clazz));
                }
            }
        } catch (Exception e) {
            log.error("Ошибка получения всех записей JDBC", e);
        }
        return list;
    }

    @SuppressWarnings("unchecked")
    private Class<? extends BaseEntity> resolveClass(String type) {
        try {
            return (Class<? extends BaseEntity>) Class.forName("ru.sfedu.sirena.model." + type);
        } catch (ClassNotFoundException e) {
            return null;
        }
    }
}