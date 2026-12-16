package ru.dharma.calendar.core;

import org.junit.Test;
import static org.junit.Assert.*;

public class VibrationPatternTest {
    @Test public void requestedPatternsHaveOneShortOneLongOrTwoShortPulses(){
        assertArrayEquals(new long[]{0,200},VibrationPattern.timings(0));
        assertArrayEquals(new long[]{0,700},VibrationPattern.timings(1));
        assertArrayEquals(new long[]{0,200,180,200},VibrationPattern.timings(2));
    }
    @Test public void invalidChoiceIsRejected(){assertThrows(IllegalArgumentException.class,()->VibrationPattern.timings(-1));assertThrows(IllegalArgumentException.class,()->VibrationPattern.timings(3));}
}
