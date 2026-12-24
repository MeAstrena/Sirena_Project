package ru.sfedu.sirena.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.vosk.LibVosk;
import org.vosk.LogLevel;
import org.vosk.Model;
import org.vosk.Recognizer;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.TargetDataLine;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

public class SpeechRecognizer {
    static {
        System.setProperty("jna.encoding", "UTF-8");
    }

    private static final Logger log = LogManager.getLogger(SpeechRecognizer.class);
    private final Model model;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private Recognizer recognizer;

    public SpeechRecognizer() {
        System.setProperty("jna.encoding", "UTF-8");
        LibVosk.setLogLevel(LogLevel.WARNINGS);
        try {
            this.model = new Model("model");
        } catch (Exception e) {
            log.error("Ошибка загрузки модели Vosk. Проверь папку 'model' в корне проекта.", e);
            throw new RuntimeException(e);
        }
    }

    /**
     * Инициализирует распознаватель и грамматику фраз.
     * @param allowedPhrases список фраз из базы команд
     */
    public synchronized void initGrammar(List<String> allowedPhrases) {
        closeRecognizer();
        try {
            recognizer = new Recognizer(model, 16000);
            if (allowedPhrases != null) {
                log.info("Свободное распознавание запущено (команд в базе: {})", allowedPhrases.size());
            }
        } catch (Exception e) {
            log.error("Ошибка создания распознавателя Vosk", e);
            recognizer = null;
        }
    }

    /**
     * Освобождает ресурсы распознавателя.
     */
    public synchronized void closeRecognizer() {
        if (recognizer != null) {
            try {
                recognizer.close();
            } catch (Exception ignored) {
            }
            recognizer = null;
        }
    }

    /**
     * Слушает микрофон и возвращает распознанную фразу.
     * @return распознанный текст (пустая строка, если ничего не расслышано)
     */
    public String listenOnce() {
        if (recognizer == null) {
            initGrammar(Collections.emptyList());
        }
        recognizer.reset();

        AudioFormat format = new AudioFormat(16000, 16, 1, true, false);
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);

        try (TargetDataLine microphone = (TargetDataLine) AudioSystem.getLine(info)) {
            microphone.open(format);
            microphone.start();

            int stale = microphone.available();
            if (stale > 0) {
                byte[] skip = new byte[Math.min(stale, 8192)];
                microphone.read(skip, 0, skip.length);
            }

            log.info("SIRENA слушает...");
            byte[] buffer = new byte[4096];
            String lastPartial = "";
            long lastSoundTime = System.currentTimeMillis();
            long startTime = lastSoundTime;

            while (System.currentTimeMillis() - startTime < 60000) {
                int bytesRead = microphone.read(buffer, 0, buffer.length);
                if (bytesRead <= 0) continue;

                if (isSound(buffer, bytesRead)) {
                    lastSoundTime = System.currentTimeMillis();
                }

                boolean endOfSpeech = recognizer.acceptWaveForm(buffer, bytesRead);

                String partial = extractField(recognizer.getPartialResult(), "partial");
                if (!partial.isEmpty() && !partial.equals(lastPartial)) {
                    lastPartial = partial;
                    lastSoundTime = System.currentTimeMillis();
                }

                if (endOfSpeech) {
                    String full = extractField(recognizer.getResult(), "text");
                    if (!full.isEmpty()) {
                        log.info("Распознано: [{}]", full);
                        microphone.stop();
                        microphone.flush();
                        return full;
                    }
                }

                if (System.currentTimeMillis() - lastSoundTime > 5000) {
                    String finalText = extractField(recognizer.getFinalResult(), "text");
                    microphone.stop();
                    microphone.flush();
                    if (!finalText.isEmpty()) {
                        log.info("Распознано: [{}]", finalText);
                        return finalText;
                    }
                    log.debug("Тишина...");
                    return "";
                }
            }

            microphone.stop();
            microphone.flush();
            String finalText = extractField(recognizer.getFinalResult(), "text");
            if (!finalText.isEmpty()) {
                log.info("Распознано: [{}]", finalText);
            }
            return finalText;
        } catch (Exception e) {
            log.error("Ошибка записи с микрофона", e);
            return "";
        }
    }

    private boolean isSound(byte[] buffer, int length) {
        long sum = 0;
        int samples = length / 2;
        for (int i = 0; i + 1 < length; i += 2) {
            int sample = (buffer[i + 1] << 8) | (buffer[i] & 0xFF);
            sum += Math.abs(sample);
        }
        return samples > 0 && (sum / samples) > 150;
    }

    private String extractField(String rawVoskResult, String field) {
        if (rawVoskResult == null || rawVoskResult.isEmpty()) return "";
        try {
            String candidate = repairEncoding(rawVoskResult);
            JsonNode rootNode = objectMapper.readTree(candidate);
            if (rootNode.has(field)) {
                String text = rootNode.get(field).asText().trim();
                if (text.contains("?")) {
                    String second = repairEncoding(text);
                    if (!second.contains("?")) text = second;
                }
                return text;
            }
        } catch (Exception e) {
            log.error("Ошибка парсинга ответа от Vosk: {}", rawVoskResult, e);
        }
        return "";
    }

    private String repairEncoding(String input) {
        if (input == null || input.isEmpty()) return "";
        if (input.contains("Р°") || input.contains("Рµ") || input.contains("СЃ") || input.contains("Рє") || input.contains("Ð")) {
            try {
                byte[] bytes = input.getBytes("windows-1251");
                String decoded = new String(bytes, StandardCharsets.UTF_8);
                if (!decoded.contains("\uFFFD")) return decoded;
            } catch (Exception ignored) {
            }
        }
        return input;
    }
}