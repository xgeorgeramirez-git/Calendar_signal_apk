package ru.dharma.calendar.core;

import org.junit.Test;
import static org.junit.Assert.*;

public class SignalPolicyTest {
    @Test public void normalModeIncludesSoundAndVibration(){assertEquals(SignalPolicy.Mode.SOUND_AND_VIBRATION,SignalPolicy.mode(1,2));}
    @Test public void silentAndVibrateModesKeepVibration(){assertEquals(SignalPolicy.Mode.VIBRATION,SignalPolicy.mode(1,0));assertEquals(SignalPolicy.Mode.VIBRATION,SignalPolicy.mode(1,1));}
    @Test public void everyDndModeSuppressesSoundAndVibration(){for(int filter:new int[]{2,3,4})for(int ringer=0;ringer<=2;ringer++)assertEquals(SignalPolicy.Mode.QUIET,SignalPolicy.mode(filter,ringer));}
    @Test public void unknownFilterDoesNotMistakenlyMuteNormalMode(){assertEquals(SignalPolicy.Mode.SOUND_AND_VIBRATION,SignalPolicy.mode(0,2));}
}
