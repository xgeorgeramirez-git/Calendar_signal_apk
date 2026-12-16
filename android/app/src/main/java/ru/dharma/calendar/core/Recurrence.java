package ru.dharma.calendar.core;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

public final class Recurrence {
    private Recurrence() {}
    public static LocalDate futureBoundary(Event e, LocalDateTime now) {
        LocalDate d=now.toLocalDate();
        if(!d.atTime(e.time).isAfter(now))d=d.plusDays(1);
        if(d.isBefore(e.start))d=e.start;
        if(e.notBefore!=null&&d.isBefore(e.notBefore))d=e.notBefore;
        return d;
    }
    public static boolean occurs(Event e, LocalDate d) {
        if(d.isBefore(e.start) || e.notBefore!=null&&d.isBefore(e.notBefore) || d.getYear()>2100 || d.getYear()<2026 || e.until!=null && d.isAfter(e.until) || e.suppressed.contains(d)) return false;
        switch(e.repeat) {
            case NONE: return d.equals(e.start);
            case DAILY: return true;
            case WEEKLY: return ChronoUnit.DAYS.between(e.start,d)%7==0;
            case MONTHLY: return d.getDayOfMonth()==Math.min(e.start.getDayOfMonth(), d.lengthOfMonth());
            case YEARLY: return d.getMonth()==e.start.getMonth() && d.getDayOfMonth()==Math.min(e.start.getDayOfMonth(),d.lengthOfMonth());
            default: return false;
        }
    }
    public static List<LocalDate> dates(Event e, LocalDate from, LocalDate to) {
        List<LocalDate> result=new ArrayList<>();
        visitDates(e,from,to,result::add);
        return result;
    }

    /** Visit occurrences in order without allocating a list for the whole range. */
    static void visitDates(Event e, LocalDate from, LocalDate to, java.util.function.Consumer<LocalDate> visit) {
        LocalDate first = from.isBefore(e.start) ? e.start : from;
        if (e.notBefore != null && first.isBefore(e.notBefore)) first = e.notBefore;
        LocalDate end = to.isAfter(LAST_DAY) ? LAST_DAY : to;
        if (e.until != null && end.isAfter(e.until)) end = e.until;
        if (first.isAfter(end)) return;

        // Compute every candidate from the original anchor so short months never shift a series.
        long offset;
        switch (e.repeat) {
            case NONE:
                if (occurs(e, first)) visit.accept(first);
                return;
            case WEEKLY: offset = (ChronoUnit.DAYS.between(e.start, first) + 6) / 7; break;
            case MONTHLY: offset = ChronoUnit.MONTHS.between(YearMonth.from(e.start), YearMonth.from(first)); break;
            case YEARLY: offset = first.getYear() - e.start.getYear(); break;
            default: offset = ChronoUnit.DAYS.between(e.start, first);
        }
        for (;; offset++) {
            LocalDate candidate;
            switch (e.repeat) {
                case WEEKLY: candidate = e.start.plusWeeks(offset); break;
                case MONTHLY: candidate = e.start.plusMonths(offset); break;
                case YEARLY: candidate = e.start.plusYears(offset); break;
                default: candidate = e.start.plusDays(offset);
            }
            if (candidate.isAfter(end)) return;
            if (!candidate.isBefore(first) && occurs(e, candidate)) visit.accept(candidate);
        }
    }
    private static final LocalDate LAST_DAY = LocalDate.of(2100, 12, 31);
    public static boolean active(Event e, LocalDate d, LocalDate today) {
        return occurs(e,d) && activeOccurrence(e, d, today.withDayOfMonth(1));
    }
    static boolean activeOccurrence(Event e, LocalDate date, LocalDate monthStart) {
        return !date.isBefore(monthStart) && !e.completed.containsKey(date);
    }
    public static boolean retained(Event e, LocalDate d, LocalDate today) {
        if(e.forever)return true;
        Long done=e.completed.get(d);
        if(done!=null)return Instant.ofEpochMilli(done).atZone(ZoneId.systemDefault()).toLocalDate().plusDays(30).isAfter(today);
        return d.getYear()>=today.getYear();
    }
    public static List<Signal> signals(Event e, LocalDate d, ZoneId zone, Instant now) {
        List<Signal> result=new ArrayList<>();
        if(!occurs(e,d)||e.completed.containsKey(d))return result;
        Instant when=d.atTime(e.time).atZone(zone).toInstant();
        if(when.isAfter(now))result.add(new Signal(when,e.alarm?"alarm":"push",0));
        for(long minutes:e.earlyMinutes){Instant t=when.minusSeconds(minutes*60);if(t.isAfter(now))result.add(new Signal(t,"early",minutes));}
        result.sort(Comparator.comparing(s->s.when));return result;
    }
    public static final class Signal {
        public final Instant when; public final String kind; public final long earlyMinutes;
        Signal(Instant when,String kind,long earlyMinutes){this.when=when;this.kind=kind;this.earlyMinutes=earlyMinutes;}
    }
}
