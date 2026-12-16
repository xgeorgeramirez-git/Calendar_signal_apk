package ru.dharma.calendar.core;

/** Android's public filter/ringer values, kept independent for policy tests. */
public final class SignalPolicy {
    public enum Mode { SOUND_AND_VIBRATION, VIBRATION, QUIET }
    private SignalPolicy(){}
    public static Mode mode(int interruptionFilter,int ringerMode){
        if(interruptionFilter==2||interruptionFilter==3||interruptionFilter==4)return Mode.QUIET;
        return ringerMode==2?Mode.SOUND_AND_VIBRATION:Mode.VIBRATION;
    }
}
