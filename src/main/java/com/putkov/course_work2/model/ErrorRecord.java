package com.putkov.course_work2.model;

    public class ErrorRecord {

    public enum ErrorType {
        MFT,            //повреждение MFT / inode
        LOST_CLUSTER,   //потерянные кластеры
        CROSS_LINK,     //перекрёстные ссылки
        BAD_SECTOR,     //физически плохой сектор
        SLOW_SECTOR,    //медленный сектор (surface scan)
        INFO,           //информационное сообщение
        GENERAL         //общая ошибка
    }

    private final String message;
    private final ErrorType type;

    public ErrorRecord(String message, ErrorType type) {
        this.message = message;
        this.type = type;
    }

    public ErrorRecord(String message) {
        this.message = message;
        this.type = ErrorType.GENERAL;
    }

    public String getMessage()  { return message; }
    public ErrorType getType()  { return type; }

    @Override
    public String toString() {
        return getIcon() + " " + message;
    }

    private String getIcon() {
        return switch (type) {
            case MFT          -> "[!!!] [MFT]";
            case LOST_CLUSTER -> "[>>] [Потерянные кластеры]";
            case CROSS_LINK   -> "[XX] [Перекрёстные ссылки]";
            case BAD_SECTOR   -> "⛔ [Bad Sector]";
            case SLOW_SECTOR  -> "⚠ [Медленный сектор]";
            case INFO         -> "ℹ";
            case GENERAL      -> "•";
        };
    }
}