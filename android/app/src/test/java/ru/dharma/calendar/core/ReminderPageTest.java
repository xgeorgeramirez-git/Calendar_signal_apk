package ru.dharma.calendar.core;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReminderPageTest {
    private static final LocalDate START = LocalDate.of(2026,1,1), END = LocalDate.of(2100,12,31);
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd.MM.uuuu");

    @Test public void matchesDailyScanWithBoundsAndExceptions() {
        for (Event.Repeat repeat : Event.Repeat.values()) {
            Event e = new Event();
            e.repeat = repeat;
            e.start = repeat == Event.Repeat.YEARLY ? LocalDate.of(2028,2,29) : START.plusDays(30);
            e.suppressed.add(e.start.plusMonths(1));
            for (int skip : new int[]{0, 11, 367}) {
                e.notBefore = e.start.plusDays(skip);
                e.until = e.start.plusYears(5);
                List<LocalDate> expected = new ArrayList<>();
                for (LocalDate d = START; !d.isAfter(e.until); d = d.plusDays(1))
                    if (Recurrence.occurs(e, d)) expected.add(d);
                assertEquals(expected, Recurrence.dates(e, START, END));
                assertTrue(Recurrence.dates(e, END, START).isEmpty());
            }
        }
    }

    @Test public void largeRangeKeepsStableTiesAndExactCount() {
        Event daily = new Event();
        daily.start = START;
        daily.repeat = Event.Repeat.DAILY;
        Event earlier = daily.copy();
        earlier.time = LocalTime.of(8,0);
        Event tied = daily.copy();
        List<Event> events = Arrays.asList(daily, earlier, tied);
        for (int limit : new int[]{0, 2, 300, 600}) {
            ReminderPage page = ReminderPage.search(events, START, END.plusDays(1), START, 3, "", FORMAT, limit);
            assertEquals(3 * (END.toEpochDay() - START.toEpochDay() + 1), page.total());
            List<ReminderPage.Row> rows = page.orderedRows();
            assertEquals(limit, rows.size());
            for (int i = 0; i < limit; i++) {
                assertSame(i%3 == 0 ? earlier : i%3 == 1 ? daily : tied, rows.get(i).event);
                assertEquals(START.plusDays(i/3), rows.get(i).date);
            }
        }
    }

    @Test public void filtersByMonthCompletionDescriptionAndDate() {
        Event e = new Event();
        e.start = START;
        e.repeat = Event.Repeat.DAILY;
        e.description = "Врач";
        e.completed.put(START.plusDays(31), START.plusDays(31).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli());
        LocalDate today = START.plusDays(33);
        List<Event> events = Collections.singletonList(e);
        assertEquals(32, ReminderPage.search(events, START, today, today, 1, "ВРАЧ", FORMAT, 1).total());
        assertEquals(2, ReminderPage.search(events, START, today, today, 0, "", FORMAT, 1).total());
        assertEquals(1, ReminderPage.search(events, START, today, today, 3, "врач 02.02", FORMAT, 1).total());
        assertEquals(0, ReminderPage.search(events, START, today, today, 0, "01.02.2026", FORMAT, 1).total());
    }
}
