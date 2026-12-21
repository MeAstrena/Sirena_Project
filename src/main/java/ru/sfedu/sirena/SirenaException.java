package ru.sfedu.sirena;

public class SirenaException extends Exception {
    public SirenaException(String message) {
        super(message);
    }
    public SirenaException(String message, Throwable cause) {
        super(message, cause);
    }
}