package ru.dharma.calendar.core;

public final class VibrationPattern {
    private VibrationPattern(){}
    public static long[] timings(int choice){
        switch(choice){
            case 0:return new long[]{0,200};
            case 1:return new long[]{0,700};
            case 2:return new long[]{0,200,180,200};
            default:throw new IllegalArgumentException("Неизвестный вариант вибрации");
        }
    }
}
