package ru.dharma.calendar.core;

import org.junit.Test;
import static org.junit.Assert.*;

public class DateTimeInputTest {
    @Test public void hoursAndMinutesHaveIndependentBounds(){
        for(int h=0;h<24;h++)for(int m=0;m<60;m++)assertTrue(DateTimeInput.accepts(String.format(java.util.Locale.ROOT,"%02d:%02d",h,m),true));
        for(String value:new String[]{"24:00","99:10","10:60","00:99","123:00","12:345"})assertFalse(value,DateTimeInput.accepts(value,true));
    }
    @Test public void onlyNumericPartsAndFixedSeparatorsAreAccepted(){
        for(String value:new String[]{"-1:00","12:xx","12:34:56","12.34","12:34a"})assertFalse(value,DateTimeInput.accepts(value,true));
        for(String value:new String[]{"12/10/2026","123.10.2026","12.123.2026","12.10.20267","ab.10.2026"})assertFalse(value,DateTimeInput.accepts(value,false));
    }
    @Test public void dateUsesRealMonthLengthAndLeapYear(){
        for(String value:new String[]{"29.02.2028","31.01.2026","30.04.2026","28.02.2100"})assertTrue(value,DateTimeInput.accepts(value,false));
        for(String value:new String[]{"29.02.2026","29.02.2100","31.04.2026","32.01.2026","00.01.2026","01.00.2026","01.13.2026"})assertFalse(value,DateTimeInput.accepts(value,false));
    }
    @Test public void supportedYearBoundsAllowIncompleteEditing(){
        for(String value:new String[]{"01.01.2026","31.12.2100","01.01.2","01.01.20","01.01.202","01.01.210",".01.2026","01..2026",""})assertTrue(value,DateTimeInput.accepts(value,false));
        for(String value:new String[]{"01.01.2025","01.01.2101","01.01.211","01.01.19"})assertFalse(value,DateTimeInput.accepts(value,false));
    }
    @Test public void digitsAutomaticallyReceiveSeparators(){
        assertEquals("23:59",DateTimeInput.formatPartial("2359",true));assertEquals("23:",DateTimeInput.formatPartial("23",true));
        assertEquals("29.02.2028",DateTimeInput.formatPartial("29022028",false));assertEquals("29.02.",DateTimeInput.formatPartial("29.02",false));
    }
    @Test public void validSingleDigitPartsArePaddedAndIncompletePartsRemainEditable(){
        assertEquals("07:09",DateTimeInput.normalize("7:9",true));assertEquals("09.02.2028",DateTimeInput.normalize("9.2.2028",false));
        assertEquals("23:",DateTimeInput.normalize("23:",true));assertEquals("09.02.202",DateTimeInput.normalize("09.02.202",false));
    }
}
