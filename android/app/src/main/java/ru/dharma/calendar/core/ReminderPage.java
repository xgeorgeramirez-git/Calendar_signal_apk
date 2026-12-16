package ru.dharma.calendar.core;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Count every match, retaining only the first limit rows in the manager's display order. */
public final class ReminderPage {
    public static final class Row {
        public final Event event;
        public final LocalDate date;
        private final int index;

        private Row(Event event, LocalDate date, int index) {
            this.event = event;
            this.date = date;
            this.index = index;
        }
    }

    private static final Comparator<Row> ORDER = Comparator.comparing((Row r) -> r.date)
            .thenComparing(r -> r.event.time).thenComparing(r -> r.event.title)
            .thenComparingInt(r -> r.index);
    private static final Locale RU = new Locale("ru");
    private final PriorityQueue<Row> rows = new PriorityQueue<>(ORDER.reversed());
    private int total;

    private ReminderPage() {}

    public int total() { return total; }

    public List<Row> orderedRows() {
        List<Row> result = new ArrayList<>(rows);
        result.sort(ORDER);
        return result;
    }

    public static ReminderPage search(List<Event> events, LocalDate from, LocalDate to,
            LocalDate today, int section, String query, DateTimeFormatter format, int limit) {
        ReminderPage page = new ReminderPage();
        String q = query.trim().toLowerCase(RU);
        int index = 0;
        LocalDate monthStart = today.withDayOfMonth(1);
        for (Event event : events) {
            int position = index++;
            String prefix = q.isEmpty() ? "" : (event.title + " " + event.description + " ").toLowerCase(RU);
            boolean textMatch = prefix.contains(q);
            Recurrence.visitDates(event, from, to, date -> {
                if (!Recurrence.retained(event, date, today)) return;
                boolean active = Recurrence.activeOccurrence(event, date, monthStart);
                if ((section == 0 && !active) || (section == 1 && active)) return;
                if (!textMatch && !(prefix + date.format(format)).contains(q)) return;
                page.total++;
                if (limit <= 0 || (page.rows.size() == limit && date.isAfter(page.rows.peek().date))) return;
                Row row = new Row(event, date, position);
                if (page.rows.size() == limit) {
                    if (ORDER.compare(row, page.rows.peek()) >= 0) return;
                    page.rows.poll();
                }
                page.rows.add(row);
            });
        }
        return page;
    }
}
