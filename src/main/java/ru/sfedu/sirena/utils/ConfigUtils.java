package ru.sfedu.sirena.utils;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Collectors;

public class ConfigUtils {
    private static final Logger log = LogManager.getLogger(ConfigUtils.class);
    public static final String CONFIG_SYS_PROP = "config";

    public static String getConfigPath() {
        return System.getProperty(CONFIG_SYS_PROP, Constants.DEFAULT_CONFIG_PATH);
    }

    public static Properties loadProperties(String path) {
        Properties props = new Properties();
        try (InputStream is = new FileInputStream(path);
             InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
            props.load(reader);
        } catch (Exception e) {
            log.error("Ошибка чтения properties: {}", path, e);
        }
        return props;
    }

    public static List<String> getPlanetsFromProperties(String path) {
        Properties props = loadProperties(path);
        String raw = props.getProperty("planets", "");
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
    }

    public static Map<Integer, String> getMonthsFromProperties(String path) {
        Properties props = loadProperties(path);
        String raw = props.getProperty("months", "");
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> s.contains(":"))
                .map(s -> s.split(":", 2))
                .filter(arr -> arr.length == 2 && arr[0].trim().matches("\\d+"))
                .collect(Collectors.toMap(
                        arr -> Integer.parseInt(arr[0].trim()),
                        arr -> arr[1].trim(),
                        (a, b) -> a,
                        LinkedHashMap::new
                ));
    }

    public static List<String> getPlanetsFromYaml(String path) {
        List<String> result = new ArrayList<>();
        boolean inPlanets = false;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(path), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                if (trimmed.equals("planets:")) {
                    inPlanets = true;
                    continue;
                }
                if (inPlanets) {
                    if (trimmed.startsWith("-")) {
                        result.add(trimmed.substring(1).trim());
                    } else if (trimmed.endsWith(":")) {
                        inPlanets = false;
                    }
                }
            }
        } catch (Exception e) {
            log.error("Ошибка чтения YAML: {}", path, e);
        }
        return result;
    }

    public static Map<Integer, String> getMonthsFromYaml(String path) {
        Map<Integer, String> result = new LinkedHashMap<>();
        boolean inMonths = false;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(path), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                if (trimmed.equals("months:")) {
                    inMonths = true;
                    continue;
                }
                if (inMonths) {
                    if (trimmed.contains(":")) {
                        String[] parts = trimmed.split(":", 2);
                        try {
                            if (parts[0].trim().matches("\\d+")) {
                                result.put(Integer.parseInt(parts[0].trim()), parts[1].trim());
                            }
                        } catch (Exception ignored) {
                            log.warn("Некорректная строка месяца в YAML: {}", trimmed);
                        }
                    } else if (!trimmed.isEmpty() && !Character.isDigit(trimmed.charAt(0))) {
                        inMonths = false;
                    }
                }
            }
        } catch (Exception e) {
            log.error("Ошибка чтения YAML: {}", path, e);
        }
        return result;
    }

    public static List<String> getPlanetsFromXml(String path) {
        List<String> result = new ArrayList<>();
        try {
            Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(path);
            NodeList nodes = doc.getElementsByTagName("planet");
            for (int i = 0; i < nodes.getLength(); i++) {
                result.add(nodes.item(i).getTextContent().trim());
            }
        } catch (Exception e) {
            log.error("Ошибка чтения XML: {}", path, e);
        }
        return result;
    }

    public static Map<Integer, String> getMonthsFromXml(String path) {
        Map<Integer, String> result = new LinkedHashMap<>();
        try {
            Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(path);
            NodeList nodes = doc.getElementsByTagName("month");
            for (int i = 0; i < nodes.getLength(); i++) {
                Element el = (Element) nodes.item(i);
                String idStr = el.getAttribute("id");
                if (!idStr.isEmpty() && idStr.matches("\\d+")) {
                    result.put(Integer.parseInt(idStr), el.getTextContent().trim());
                }
            }
        } catch (Exception e) {
            log.error("Ошибка чтения XML: {}", path, e);
        }
        return result;
    }
}