package ru.sfedu.sirena.service;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.vosk.LibVosk;
import org.vosk.LogLevel;
import org.vosk.Model;
import org.vosk.Recognizer;

import javax.sound.sampled.*;

public class SpeechRecognizer {
    private static final Logger log = LogManager.getLogger(SpeechRecognizer.class);
    private final Model model;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public SpeechRecognizer() {
        LibVosk.setLogLevel(LogLevel.WARNINGS);
        try {
            this.model = new Model("model");
        } catch (Exception e) {
            log.error("Ошибка загрузки модели Vosk. Проверь, лежит ли папка 'model' в корне проекта.", e);
            throw new RuntimeException(e);
        }
    }

    public String listenOnce() {
        // Формат аудио для Vosk (16000 Гц, 16 бит, моно)
        AudioFormat format = new AudioFormat(16000, 16, 1, true, false);
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);

        try (TargetDataLine microphone = (TargetDataLine) AudioSystem.getLine(info);
             Recognizer recognizer = new Recognizer(model, 16000)) {

            microphone.open(format);
            microphone.start();

            log.info("SIRENA слушает... (8 секунд)");
            byte[] buffer = new byte[4096];
            long startTime = System.currentTimeMillis();
            int totalBytesRead = 0; // Счетчик прочитанных данных

            while (System.currentTimeMillis() - startTime < 8000) {
                int bytesRead = microphone.read(buffer, 0, buffer.length);
                totalBytesRead += bytesRead;

                if (recognizer.acceptWaveForm(buffer, bytesRead)) {
                    String text = extractTextFromVoskJson(recognizer.getResult());
                    if (!text.isEmpty()) {
                        log.info("Распознано: [{}]", text);
                        return text;
                    }
                }
            }

            microphone.stop();

            // Показываем, сколько байт мы вообще записали (если 0 - микрофон молчит)
            log.info("Записано байт с микрофона: {}", totalBytesRead);

            String text = extractTextFromVoskJson(recognizer.getFinalResult());

            if (!text.isEmpty()) {
                log.info("Распознано: [{}]", text);
            } else {
                log.info("Ничего не расслышал...");
            }

            return text;

        } catch (Exception e) {
            log.error("Ошибка записи с микрофона. Возможно, он занят другой программой (Discord, Zoom) или Java не имеет к нему доступа.", e);
            return "";
        }
    }

    private String extractTextFromVoskJson(String rawVoskResult) {
        if (rawVoskResult == null || rawVoskResult.isEmpty()) {
            return "";
        }
        try {
            // Возвращаем костыль, который чинит кодировку в Windows
            String fixedJson = new String(rawVoskResult.getBytes("windows-1251"), StandardCharsets.UTF_8);

            JsonNode rootNode = objectMapper.readTree(fixedJson);
            if (rootNode.has("text")) {
                return rootNode.get("text").asText().trim();
            }
        } catch (Exception e) {
            log.error("Ошибка парсинга ответа от Vosk: {}", rawVoskResult, e);
        }
        return "";
    }}