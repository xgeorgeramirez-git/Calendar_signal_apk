package ru.dharma.calendar.core;

import java.time.*;
import java.util.*;

/** One record per series; overrides and completion belong to an occurrence date. */
public final class Event {
    public String id = UUID.randomUUID().toString();
    public String familyId = id;
    public String title = "", description = "";
    public LocalDate start = LocalDate.now(), until, notBefore;
    public LocalTime time = LocalTime.of(9, 0);
    public Repeat repeat = Repeat.NONE;
    public boolean alarm, forever;
    public List<Long> earlyMinutes = new ArrayList<>();
    public Map<LocalDate, Long> completed = new HashMap<>();
    public Set<LocalDate> suppressed = new HashSet<>();
    public enum Repeat { NONE, DAILY, WEEKLY, MONTHLY, YEARLY }

    public Event copy() {
        Event e = new Event();
        e.id=id; e.familyId=familyId; e.title=title; e.description=description; e.start=start; e.until=until;e.notBefore=notBefore;
        e.time=time; e.repeat=repeat; e.alarm=alarm; e.forever=forever;
        e.earlyMinutes=new ArrayList<>(earlyMinutes); e.completed=new HashMap<>(completed); e.suppressed=new HashSet<>(suppressed);
        return e;
    }
    public void validate() {
        if (id==null || id.trim().isEmpty() || id.length()>128 || familyId==null || familyId.length()>128) throw new IllegalArgumentException("Некорректный идентификатор");
        if (title==null || title.trim().isEmpty()) throw new IllegalArgumentException("Введите название");
        if(description==null || description.length()>500) throw new IllegalArgumentException("Описание — до 500 символов");
        if (start==null || time==null || repeat==null || start.getYear()<2026 || start.getYear()>2100) throw new IllegalArgumentException("Дата должна быть в пределах 2026–2100");
        if (until!=null && (until.isBefore(start) || until.getYear()>2100)) throw new IllegalArgumentException("Дата окончания раньше начала или после 2100 года");
        if(notBefore!=null&&(notBefore.isBefore(start)||notBefore.getYear()>2100))throw new IllegalArgumentException("Ошибка начала серии");
        if(earlyMinutes.size()>50) throw new IllegalArgumentException("Слишком много интервалов");
        Set<Long> seen=new HashSet<>();
        for(Long m:earlyMinutes) if(m==null || m<=0 || m>52596000L || !seen.add(m)) throw new IllegalArgumentException("Интервалы должны быть положительными и различными");
    }
}
