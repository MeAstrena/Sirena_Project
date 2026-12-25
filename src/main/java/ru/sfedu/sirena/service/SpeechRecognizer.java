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
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class SpeechRecognizer {
    static {
        System.setProperty("jna.encoding", "UTF-8");
    }

    private static final Logger log = LogManager.getLogger(SpeechRecognizer.class);
    private static final Set<String> MISSING_IN_VOSK = Set.of("скрой", "дискорд", "файрфокс");
    private static final Map<String, String> LATIN_TO_CYR = Map.ofEntries(
            Map.entry("chrome", "хром"),
            Map.entry("opera", "опера"),
            Map.entry("edge", "эдж"),
            Map.entry("yandex", "яндекс"),
            Map.entry("browser", "браузер"),
            Map.entry("firefox", "браузер"),
            Map.entry("discord", "скотт"),
            Map.entry("telegram", "телеграм"),
            Map.entry("notepad", "блокнот"),
            Map.entry("youtube", "ютуб"),
            Map.entry("calc", "калькулятор"),
            Map.entry("calculator", "калькулятор")
    );

    private final Model model;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private Recognizer recognizer;
    private List<String> grammarPhrases = Collections.emptyList();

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
        this.grammarPhrases = cleanPhrases(allowedPhrases);
        closeRecognizer();
        try {
            if (grammarPhrases.isEmpty()) {
                recognizer = new Recognizer(model, 16000);
                log.info("Распознавание речи: свободный режим (команд нет)");
            } else {
                String grammar = objectMapper.writeValueAsString(grammarPhrases);
                recognizer = new Recognizer(model, 16000, grammar);
                log.info("Распознавание речи: грамматика загружена ({} фраз)", grammarPhrases.size());
            }
        } catch (Exception e) {
            log.error("Ошибка создания распознавателя с грамматикой, fallback на свободный режим", e);
            try {
                recognizer = new Recognizer(model, 16000);
            } catch (Exception ex) {
                log.error("Не удалось создать распознаватель Vosk", ex);
                recognizer = null;
            }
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
            initGrammar(grammarPhrases);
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

            log.debug("SIRENA слушает...");
            byte[] buffer = new byte[4096];
            StringBuilder collected = new StringBuilder();
            long startTime = System.currentTimeMillis();
            long lastSpeechTime = startTime;

            while (System.currentTimeMillis() - startTime < 8000) {
                int bytesRead = microphone.read(buffer, 0, buffer.length);
                if (bytesRead <= 0) continue;

                if (isSound(buffer, bytesRead)) {
                    lastSpeechTime = System.currentTimeMillis();
                }

                boolean endOfSpeech = recognizer.acceptWaveForm(buffer, bytesRead);

                if (endOfSpeech) {
                    String text = extractField(recognizer.getResult(), "text");
                    if (!text.isEmpty()) {
                        if (collected.length() > 0) collected.append(" ");
                        collected.append(text);
                        log.info("Распознано: [{}]", collected);
                        microphone.stop();
                        microphone.flush();
                        return collected.toString().trim();
                    }
                }

                // Быстрое завершение: 1.2 секунды тишины после речи
                if (collected.length() > 0 && System.currentTimeMillis() - lastSpeechTime > 1200) {
                    break;
                }
                // Если совсем ничего не сказано за 3 секунды после старта
                if (collected.length() == 0 && System.currentTimeMillis() - lastSpeechTime > 3000) {
                    break;
                }
            }

            microphone.stop();
            microphone.flush();

            String tail = extractField(recognizer.getFinalResult(), "text");
            if (!tail.isEmpty()) {
                if (collected.length() > 0) collected.append(" ");
                collected.append(tail);
            }

            String result = collected.toString().trim();
            if (!result.isEmpty()) {
                log.info("Распознано: [{}]", result);
            }
            return result;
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

    private List<String> cleanPhrases(List<String> allowedPhrases) {
        if (allowedPhrases == null || allowedPhrases.isEmpty()) return Collections.emptyList();
        Set<String> clean = new LinkedHashSet<>();
        for (String raw : allowedPhrases) {
            if (raw == null) continue;
            String fixed = raw.trim().toLowerCase(Locale.ROOT).replace("ё", "е");
            if (fixed.isEmpty() || fixed.contains("?")) continue;

            String[] tokens = fixed.split("\\s+");
            List<String> converted = new ArrayList<>();
            boolean valid = true;
            boolean hasCyrillic = false;

            for (String token : tokens) {
                String mapped = LATIN_TO_CYR.getOrDefault(token, token);
                if (MISSING_IN_VOSK.contains(mapped)) {
                    valid = false;
                    break;
                }
                if (mapped.matches(".*[а-я].*")) hasCyrillic = true;
                if (!mapped.matches("[a-z]+")) converted.add(mapped);
            }

            if (valid && hasCyrillic && !converted.isEmpty()) {
                clean.add(String.join(" ", converted));
            }
        }
        return new ArrayList<>(clean);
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