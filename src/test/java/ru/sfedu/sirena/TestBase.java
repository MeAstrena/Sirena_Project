package ru.sfedu.sirena;

import ru.sfedu.sirena.model.GameMacro;
import ru.sfedu.sirena.model.HistoryContent;
import ru.sfedu.sirena.model.MacroStep;
import ru.sfedu.sirena.model.Reminder;
import ru.sfedu.sirena.model.User;
import ru.sfedu.sirena.model.UserRole;
import ru.sfedu.sirena.model.VoiceCommand;
import ru.sfedu.sirena.utils.Constants;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public abstract class TestBase {
    private static final AtomicLong ID_GENERATOR = new AtomicLong(10_000L);

    protected static long nextId() {
        return ID_GENERATOR.incrementAndGet();
    }

    public VoiceCommand createVoiceCommand() {
        return createVoiceCommand(nextId(), "Открой браузер", "open_browser");
    }

    public VoiceCommand createVoiceCommand(Long id, String phrase, String action) {
        VoiceCommand cmd = new VoiceCommand();
        cmd.setId(id);
        cmd.setTriggerPhrase(phrase);
        cmd.setActionPayload(action);
        return cmd;
    }

    public GameMacro createGameMacro() {
        return createGameMacro(nextId(), "Быстрый крафт");
    }

    public GameMacro createGameMacro(Long id, String macroName) {
        GameMacro macro = new GameMacro();
        macro.setId(id);
        macro.setMacroName(macroName);
        return macro;
    }

    public MacroStep createMacroStep() {
        return createMacroStep(nextId(), 1, "E,CTRL+C");
    }

    public MacroStep createMacroStep(Long id, Integer order, String keySequence) {
        MacroStep step = new MacroStep();
        step.setId(id);
        step.setStepOrder(order);
        step.setKeySequence(keySequence);
        return step;
    }

    public Reminder createReminder() {
        return createReminder(nextId(), "Позвонить маме", "2026-12-31 18:00");
    }

    public Reminder createReminder(Long id, String taskText, String triggerTime) {
        Reminder reminder = new Reminder();
        reminder.setId(id);
        reminder.setTaskText(taskText);
        reminder.setTriggerTime(triggerTime);
        return reminder;
    }

    public User createUser() {
        return createUser(nextId(), "test_user", "hash123", UserRole.USER);
    }

    public User createUser(Long id, String login, String passwordHash, UserRole role) {
        User user = new User();
        user.setId(id);
        user.setLogin(login);
        user.setPasswordHash(passwordHash);
        user.setRole(role);
        return user;
    }

    public HistoryContent createHistoryContent() {
        HistoryContent history = new HistoryContent();
        history.setId(UUID.randomUUID().toString());
        history.setClassName("VoiceCommand");
        history.setCreatedDate(LocalDateTime.now());
        history.setActor(Constants.ACTOR_SYSTEM);
        history.setMethodName("testMethod");
        history.setObjectJson("{}");
        history.setStatus("SUCCESS");
        return history;
    }
}