package ru.sfedu.sirena;

import ru.sfedu.sirena.model.GameMacro;
import ru.sfedu.sirena.model.MacroStep;
import ru.sfedu.sirena.model.Reminder;
import ru.sfedu.sirena.model.VoiceCommand;

public abstract class TestBase {

    public VoiceCommand createVoiceCommand() {
        VoiceCommand cmd = new VoiceCommand();
        cmd.setId(1L);
        cmd.setTriggerPhrase("Открой браузер");
        cmd.setActionPayload("open_browser");
        return cmd;
    }

    public GameMacro createGameMacro() {
        GameMacro macro = new GameMacro();
        macro.setId(2L);
        macro.setMacroName("Быстрый крафт");
        return macro;
    }

    public MacroStep createMacroStep() {
        MacroStep step = new MacroStep();
        step.setId(3L);
        step.setStepOrder(1);
        step.setKeySequence("E,CTRL+C");
        return step;
    }

    public Reminder createReminder() {
        Reminder reminder = new Reminder();
        reminder.setId(4L);
        reminder.setTaskText("Позвонить маме");
        reminder.setTriggerTime("2026-12-31 18:00");
        return reminder;
    }
}