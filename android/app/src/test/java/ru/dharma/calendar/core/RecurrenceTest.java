package ru.dharma.calendar.core;

import org.junit.Test;
import java.time.*;
import java.util.*;
import static org.junit.Assert.*;

public class RecurrenceTest {
    Event event(String date,Event.Repeat repeat){Event e=new Event();e.title="Проверка";e.start=LocalDate.parse(date);e.repeat=repeat;return e;}
    @Test public void monthly31ClampsAndRestores(){Event e=event("2026-01-31",Event.Repeat.MONTHLY);assertTrue(Recurrence.occurs(e,LocalDate.of(2026,2,28)));assertTrue(Recurrence.occurs(e,LocalDate.of(2026,3,31)));assertFalse(Recurrence.occurs(e,LocalDate.of(2026,3,28)));}
    @Test public void leapDayRestores(){Event e=event("2028-02-29",Event.Repeat.YEARLY);assertTrue(Recurrence.occurs(e,LocalDate.of(2029,2,28)));assertTrue(Recurrence.occurs(e,LocalDate.of(2032,2,29)));assertFalse(Recurrence.occurs(e,LocalDate.of(2032,2,28)));}
    @Test public void century2100NotLeap(){Event e=event("2028-02-29",Event.Repeat.YEARLY);assertTrue(Recurrence.occurs(e,LocalDate.of(2100,2,28)));}
    @Test public void weeklyAcrossYear(){Event e=event("2026-12-28",Event.Repeat.WEEKLY);assertTrue(Recurrence.occurs(e,LocalDate.of(2027,1,4)));assertFalse(Recurrence.occurs(e,LocalDate.of(2027,1,3)));}
    @Test public void dailyAndNone(){Event e=event("2026-10-12",Event.Repeat.DAILY);assertTrue(Recurrence.occurs(e,e.start.plusDays(1)));e.repeat=Event.Repeat.NONE;assertFalse(Recurrence.occurs(e,e.start.plusDays(1)));}
    @Test public void untilInclusive(){Event e=event("2026-10-12",Event.Repeat.DAILY);e.until=e.start.plusDays(2);assertEquals(3,Recurrence.dates(e,e.start,e.start.plusDays(10)).size());}
    @Test public void supportBoundaries(){Event e=event("2026-01-01",Event.Repeat.DAILY);assertFalse(Recurrence.occurs(e,e.start.minusDays(1)));assertTrue(Recurrence.occurs(e,LocalDate.of(2100,12,31)));assertFalse(Recurrence.occurs(e,LocalDate.of(2101,1,1)));}
    @Test public void completionOnlyOneOccurrence(){Event e=event("2026-10-12",Event.Repeat.DAILY);e.completed.put(e.start,1L);assertFalse(Recurrence.active(e,e.start,e.start));assertTrue(Recurrence.active(e,e.start.plusDays(1),e.start));}
    @Test public void overdueActiveUntilMonthEnd(){Event e=event("2026-10-12",Event.Repeat.NONE);assertTrue(Recurrence.active(e,e.start,LocalDate.of(2026,10,31)));assertFalse(Recurrence.active(e,e.start,LocalDate.of(2026,11,1)));}
    @Test public void incompleteHistoryExpiresNextYear(){Event e=event("2026-10-12",Event.Repeat.NONE);assertTrue(Recurrence.retained(e,e.start,LocalDate.of(2026,12,31)));assertFalse(Recurrence.retained(e,e.start,LocalDate.of(2027,1,1)));e.forever=true;assertTrue(Recurrence.retained(e,e.start,LocalDate.of(2027,1,1)));}
    @Test public void completedExpiresAfter30Days(){Event e=event("2026-10-12",Event.Repeat.NONE);e.completed.put(e.start,e.start.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli());assertTrue(Recurrence.retained(e,e.start,e.start.plusDays(29)));assertFalse(Recurrence.retained(e,e.start,e.start.plusDays(30)));}
    @Test public void alarmHasNoMainPush(){Event e=event("2026-10-12",Event.Repeat.NONE);e.alarm=true;e.earlyMinutes=Arrays.asList(30L,60L);List<Recurrence.Signal>s=Recurrence.signals(e,e.start,ZoneId.of("Europe/Moscow"),Instant.parse("2026-10-11T00:00:00Z"));assertEquals(3,s.size());assertEquals(0,s.stream().filter(x->x.kind.equals("push")).count());assertEquals(2,s.stream().filter(x->x.kind.equals("early")).count());}
    @Test public void noPastSignals(){Event e=event("2026-10-12",Event.Repeat.NONE);e.earlyMinutes=Arrays.asList(30L);assertTrue(Recurrence.signals(e,e.start,ZoneId.of("UTC"),Instant.parse("2026-10-12T10:00:00Z")).isEmpty());}
    @Test public void doneCancelsEverySignal(){Event e=event("2026-10-12",Event.Repeat.NONE);e.completed.put(e.start,1L);assertTrue(Recurrence.signals(e,e.start,ZoneId.of("UTC"),Instant.EPOCH).isEmpty());}
    @Test public void followsLocalTimezone(){Event e=event("2026-10-12",Event.Repeat.NONE);e.time=LocalTime.of(15,0);Instant a=Recurrence.signals(e,e.start,ZoneId.of("Europe/Moscow"),Instant.EPOCH).get(0).when;Instant b=Recurrence.signals(e,e.start,ZoneId.of("Asia/Yekaterinburg"),Instant.EPOCH).get(0).when;assertEquals(7200,Duration.between(b,a).getSeconds());}
    @Test public void earlyDayExactly24HoursAcrossDst(){Event e=event("2026-03-29",Event.Repeat.NONE);e.earlyMinutes=Arrays.asList(1440L);List<Recurrence.Signal>s=Recurrence.signals(e,e.start,ZoneId.of("Europe/Berlin"),Instant.EPOCH);assertEquals(86400,Duration.between(s.get(0).when,s.get(1).when).getSeconds());}
    @Test public void validationRejectsDuplicates(){Event e=event("2026-10-12",Event.Repeat.NONE);e.earlyMinutes=Arrays.asList(30L,30L);assertThrows(IllegalArgumentException.class,e::validate);}
    @Test public void validationRejectsEmptyTitleAndInvalidUntil(){Event e=event("2026-10-12",Event.Repeat.NONE);e.title=" ";assertThrows(IllegalArgumentException.class,e::validate);e.title="x";e.until=e.start.minusDays(1);assertThrows(IllegalArgumentException.class,e::validate);}
    @Test public void futureEditPreservesOriginalAnchor(){Event e=event("2026-01-31",Event.Repeat.MONTHLY);e.notBefore=LocalDate.of(2026,2,28);assertFalse(Recurrence.occurs(e,e.start));assertTrue(Recurrence.occurs(e,LocalDate.of(2026,2,28)));assertTrue(Recurrence.occurs(e,LocalDate.of(2026,3,31)));}
    @Test public void removedInstanceDoesNotStopSeries(){Event e=event("2026-10-12",Event.Repeat.DAILY);e.suppressed.add(e.start);assertFalse(Recurrence.occurs(e,e.start));assertTrue(Recurrence.occurs(e,e.start.plusDays(1)));}
    @Test public void dayColorPriorities(){assertEquals(DayStyle.HOLIDAY,DayStyle.type(LocalDate.of(2026,6,12),DayStyle.HOLIDAY,DayStyle.SHORT));assertEquals(DayStyle.WORK,DayStyle.type(LocalDate.of(2026,10,17),DayStyle.WORK,null));assertEquals(DayStyle.WEEKEND,DayStyle.type(LocalDate.of(2026,10,17),null,null));}
    @Test public void outlineThresholds(){assertFalse(DayStyle.outlined(DayStyle.WORK,1));assertTrue(DayStyle.outlined(DayStyle.WORK,2));assertTrue(DayStyle.outlined(DayStyle.HOLIDAY,1));assertFalse(DayStyle.outlined(DayStyle.HOLIDAY,0));assertEquals(0xFFFFFFFF,DayStyle.color(DayStyle.WORK,0,DayStyle.BLUE));}
    @Test public void seriesEditKeepsPastOccurrenceToday(){Event e=event("2026-10-10",Event.Repeat.DAILY);assertEquals(LocalDate.of(2026,10,13),Recurrence.futureBoundary(e,LocalDateTime.of(2026,10,12,10,0)));}
    @Test public void seriesEditIncludesUpcomingOccurrenceToday(){Event e=event("2026-10-10",Event.Repeat.DAILY);assertEquals(LocalDate.of(2026,10,12),Recurrence.futureBoundary(e,LocalDateTime.of(2026,10,12,8,0)));}
    @Test public void futureBoundaryRespectsSeriesBeginning(){Event e=event("2026-11-01",Event.Repeat.DAILY);e.notBefore=LocalDate.of(2026,12,1);assertEquals(e.notBefore,Recurrence.futureBoundary(e,LocalDateTime.of(2026,10,12,8,0)));}
}
