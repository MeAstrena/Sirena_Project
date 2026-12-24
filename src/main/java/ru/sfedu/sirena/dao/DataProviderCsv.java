package ru.sfedu.sirena.dao;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.sfedu.sirena.SirenaException;
import ru.sfedu.sirena.model.BaseEntity;
import ru.sfedu.sirena.model.GameMacro;
import ru.sfedu.sirena.model.MacroStep;
import ru.sfedu.sirena.model.Reminder;
import ru.sfedu.sirena.model.VoiceCommand;
import ru.sfedu.sirena.utils.Constants;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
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
        fixEncodingIfNeeded(file);
    }

    private void fixEncodingIfNeeded(File file) {
        if (!file.exists() || file.length() == 0) return;
        try {
            byte[] bytes = Files.readAllBytes(file.toPath());
            Charset decoderCharset = StandardCharsets.UTF_8;
            try {
                decoderCharset.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes));
            } catch (CharacterCodingException ex) {
                String repaired = new String(bytes, Charset.forName("windows-1251"));
                Files.writeString(file.toPath(), repaired, StandardCharsets.UTF_8);
                log.warn("CSV перекодирован из windows-1251 в UTF-8: {}", file.getPath());
            }
        } catch (Exception e) {
            log.debug("Не удалось проверить кодировку CSV: {}", e.getMessage());
        }
    }

    @Override
    public boolean saveRecord(BaseEntity entity) {
        File file = new File(Constants.CSV_FILE_PATH);
        fixEncodingIfNeeded(file);
        try (BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(file, true), StandardCharsets.UTF_8))) {

            if (file.exists() && file.length() > 0) {
                try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(file, "r")) {
                    raf.seek(file.length() - 1);
                    int lastByte = raf.read();
                    if (lastByte != '\n' && lastByte != '\r') {
                        writer.write("\n");
                    }
                }
            }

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

            writer.write(String.valueOf(entity.getId()));
            writer.write(",");
            writer.write(type);
            writer.write(",");
            writer.write(data1 != null ? data1 : "");
            writer.write(",");
            writer.write(data2 != null ? data2 : "");
            writer.write("\n");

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
        fixEncodingIfNeeded(file);

        File tempFile = new File(Constants.CSV_FILE_PATH + ".tmp");
        boolean deleted = false;

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8));
             BufferedWriter writer = new BufferedWriter(
                     new OutputStreamWriter(new FileOutputStream(tempFile), StandardCharsets.UTF_8))) {

            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(",", 4);
                if (parts.length >= 2 && !parts[0].equals("null") && !parts[0].trim().isEmpty()) {
                    try {
                        if (Long.parseLong(parts[0].trim()) == id) {
                            deleted = true;
                            continue;
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
                writer.write(line);
                writer.write("\n");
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
        fixEncodingIfNeeded(file);

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            list = reader.lines()
                    .map(line -> line.split(",", 4))
                    .filter(parts -> parts.length >= 3 && !parts[0].equals("null") && !parts[0].trim().isEmpty())
                    .map(this::parseLine)                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.error("Ошибка чтения CSV", e);
        }
        return list;
    }

    private BaseEntity parseLine(String[] parts) {
        try {
            long id = Long.parseLong(parts[0].trim());
            if (parts[1].contains("|") || parts[1].toLowerCase().contains("откр") || parts.length == 3) {
                VoiceCommand c = new VoiceCommand();
                c.setId(id);
                c.setTriggerPhrase(parts[1].trim());
                String action = parts.length > 2 ? parts[2].trim() : "";
                if (action.contains(",")) {
                    action = action.split(",")[0].trim();
                }
                if (action.matches("screenshot\\d+")) {
                    action = "screenshot";
                }
                c.setActionPayload(action);
                return c;
            }

            String type = parts[1].trim();
            String d1 = parts[2] != null ? parts[2] : "";
            String d2 = parts[3];

            switch (type) {
                case "VoiceCommand":
                    VoiceCommand c = new VoiceCommand();
                    c.setId(id);
                    c.setTriggerPhrase(d1);
                    c.setActionPayload(d2);
                    return c;
                case "GameMacro":
                    GameMacro m = new GameMacro();
                    m.setId(id);
                    m.setMacroName(d1);
                    return m;
                case "MacroStep":
                    MacroStep s = new MacroStep();
                    s.setId(id);
                    s.setStepOrder(Integer.parseInt(d1.isEmpty() ? "0" : d1));
                    s.setKeySequence(d2);
                    return s;
                case "Reminder":
                    Reminder r = new Reminder();
                    r.setId(id);
                    r.setTaskText(d1);
                    r.setTriggerTime(d2);
                    return r;
                default:
                    return null;
            }
        } catch (Exception e) {
            log.warn("Пропущена некорректная строка CSV: {}", String.join(",", parts));
            return null;
        }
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