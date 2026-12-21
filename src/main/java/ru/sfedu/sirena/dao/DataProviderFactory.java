package ru.sfedu.sirena.dao;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.sfedu.sirena.utils.ConfigUtils;

import java.util.Properties;

public class DataProviderFactory {
    private static final Logger log = LogManager.getLogger(DataProviderFactory.class);

    public static IDataProvider getProvider(String type) {
        String providerType = type;
        if (providerType == null || providerType.trim().isEmpty()) {
            Properties props = ConfigUtils.loadProperties(ConfigUtils.getConfigPath());
            providerType = props.getProperty("db.path", "csv");
            log.info("Провайдер взят из конфигурации: {}", providerType);
        }
        switch (providerType.trim().toLowerCase()) {
            case "xml":
                log.info("Выбран XML провайдер");
                return new DataProviderXml();
            case "jdbc":
            case "db":
                log.info("Выбран JDBC провайдер");
                return new DataProviderJdbc();
            case "csv":
            default:
                log.info("Выбран CSV провайдер");
                return new DataProviderCsv();
        }
    }
}