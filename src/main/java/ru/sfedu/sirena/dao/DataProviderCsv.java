package ru.sfedu.sirena.dao;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.sfedu.sirena.SirenaException;
import ru.sfedu.sirena.model.*;
import ru.sfedu.sirena.utils.Constants;

import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

public class DataProviderCsv implements IDataProvider {
    private static final Logger log = LogManager.getLogger(DataProviderCsv.class);

    public DataProviderCsv() {
        initDataSource();
    }

    @Override
    public void initDataSource() {
        File file = new File(Constants.CSV_FILE_PATH);
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            if (!parent.mkdirs()) {
                log.warn("Не удалось создать директорию: {}", parent);
            }
        }
    }

    @Override
    public boolean saveRecord(BaseEntity entity) {
        try (FileWriter writer = new FileWriter(Constants.CSV_FILE_PATH, true)) {
            String type = entity.getClass().getSimpleName();
            String data1 = "";
            String data2 = "";

            if (entity instanceof VoiceCommand) {
                VoiceCommand c = (VoiceCommand) entity;
                data1 = c.getTriggerPhrase();
                data2 = c.getActionPayload();
            } else if (entity instanceof GameMacro) {
                GameMacro m = (GameMacro) entity;
                data1 = m.getMacroName();
            } else if (entity instanceof MacroStep) {
                MacroStep s = (MacroStep) entity;
                data1 = String.valueOf(s.getStepOrder());
                data2 = s.getKeySequence();
            } else if (entity instanceof Reminder) {
                Reminder r = (Reminder) entity;
                data1 = r.getTaskText();
                data2 = r.getTriggerTime();
            }

            writer.append(String.valueOf(entity.getId())).append(",")
                    .append(type).append(",")
                    .append(data1 != null ? data1 : "").append(",")
                    .append(data2 != null ? data2 : "").append("\n");

            log.debug("CSV: Сохранено [{}] id={}", type, entity.getId());
            return true;
        } catch (IOException e) {
            log.error("Ошибка записи в CSV", e);
            return false;
        }
    }

    @Override
    public boolean deleteRecord(Long id) {
        File file = new File(Constants.CSV_FILE_PATH);
        if (!file.exists()) return false;

        File tempFile = new File(Constants.CSV_FILE_PATH + ".tmp");
        boolean deleted = false;

        try (BufferedReader reader = new BufferedReader(new FileReader(file));
             BufferedWriter writer = new BufferedWriter(new FileWriter(tempFile))) {

            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(",", -1);
                if (parts.length >= 2 && !parts[0].equals("null") && !parts[0].trim().isEmpty()) {
                    if (Long.parseLong(parts[0]) == id) {
                        deleted = true;
                        continue;
                    }
                }
                writer.write(line + "\n");
            }
        } catch (Exception e) {
            log.error("Ошибка удаления из CSV", e);
            return false;
        }

        if (deleted) {
            if (file.delete()) {
                if (!tempFile.renameTo(file)) {
                    log.warn("Не удалось переименовать временный файл: {}", tempFile);
                }
            } else {
                log.warn("Не удалось удалить исходный файл: {}", file);
            }
        } else {
            if (!tempFile.delete()) {
                log.warn("Не удалось удалить временный файл: {}", tempFile);
            }
        }
        return deleted;
    }

    @Override
    public Optional<BaseEntity> getRecordById(Long id) {
        return getAllRecords().stream()
                .filter(e -> e.getId() != null && e.getId().equals(id))
                .findFirst();
    }

    @Override
    public List<BaseEntity> getAllRecords() {
        List<BaseEntity> list = new ArrayList<>();
        File file = new File(Constants.CSV_FILE_PATH);
        if (!file.exists()) return list;

        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            list = reader.lines()
                    .map(line -> line.split(",", 4))
                    .filter(parts -> parts.length >= 3 && !parts[0].equals("null") && !parts[0].trim().isEmpty())
                    .map(parts -> {
                        BaseEntity entity = null;
                        long id = Long.parseLong(parts[0]);
                        String type = parts[1];
                        String d1 = parts[2];
                        String d2 = parts.length > 3 ? parts[3] : "";

                        switch (type) {
                            case "VoiceCommand":
                                VoiceCommand c = new VoiceCommand();
                                c.setId(id);
                                c.setTriggerPhrase(d1);
                                c.setActionPayload(d2);
                                entity = c;
                                break;
                            case "GameMacro":
                                GameMacro m = new GameMacro();
                                m.setId(id);
                                m.setMacroName(d1);
                                entity = m;
                                break;
                            case "MacroStep":
                                MacroStep s = new MacroStep();
                                s.setId(id);
                                s.setStepOrder(Integer.parseInt(d1.isEmpty() ? "0" : d1));
                                s.setKeySequence(d2);
                                entity = s;
                                break;
                            case "Reminder":
                                Reminder r = new Reminder();
                                r.setId(id);
                                r.setTaskText(d1);
                                r.setTriggerTime(d2);
                                entity = r;
                                break;
                            default:
                                break;
                        }
                        return entity;
                    })
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.error("Ошибка чтения CSV", e);
        }
        return list;
    }

    public void uploadFile(String fileName) throws SirenaException {
        if (fileName == null || fileName.trim().isEmpty()) {
            log.error("Пустое имя файла");
            throw new SirenaException("Имя файла не может быть пустым");
        }
        try (FileInputStream stream = new FileInputStream(fileName)) {
            if (stream.available() < 0) {
                throw new IOException("Файл недоступен для чтения: " + fileName);
            }
            log.debug("Файл открыт: {}", fileName);
        } catch (IOException e) {
            log.error("Ошибка открытия файла: {}", fileName, e);
            throw new SirenaException("something wrong!", e);
        }
    }
}