package ru.dharma.calendar;

import android.content.Context;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import ru.dharma.calendar.core.*;

/** Atomic, private local storage. A failed import never changes the current file. */
public final class Repository {
    private final AtomicFile file;
    public final List<Event> events=new ArrayList<>();
    public final Map<LocalDate,Mark> marks=new HashMap<>();
    public final Map<LocalDate,Integer> colors=new HashMap<>();
    public final Map<Integer,JSONObject> official=new HashMap<>();
    public float textScale=1;
    public int vibrationPattern=2,signalVolume=100;
    public String signalSound="alarm_chime";
    public String pushSound="notification_chime";
    public int pushChannelRevision=0;
    public String loadError;
    public Repository(Context context){
        file=new AtomicFile(new File(context.getFilesDir(),"calendar-v1.json"));
        if(file.getBaseFile().exists()||new File(file.getBaseFile().getPath()+".bak").exists())try{read(new JSONObject(new String(file.readFully(),StandardCharsets.UTF_8)),false);}catch(Exception e){loadError="Не удалось прочитать данные. Файл сохранён; восстановите резервную копию. "+e.getMessage();}
    }
    public static final class Mark {
        public int type;public String name;
        public Mark(int type,String name){this.type=type;this.name=name;}
    }
    public static final class Occurrence {
        public final Event event;public final LocalDate date;
        Occurrence(Event e,LocalDate d){event=e;date=d;}
        public String key(){return event.id+"/"+date;}
        public boolean done(){return event.completed.containsKey(date);}
    }
    public Event find(String id){for(Event e:events)if(e.id.equals(id))return e;return null;}
    public List<Occurrence> occurrences(LocalDate from,LocalDate to){
        List<Occurrence> list=new ArrayList<>();LocalDate now=LocalDate.now();
        for(Event e:events)for(LocalDate d:Recurrence.dates(e,from,to))if(Recurrence.retained(e,d,now))list.add(new Occurrence(e,d));
        list.sort(Comparator.comparing((Occurrence o)->o.date).thenComparing(o->o.event.time).thenComparing(o->o.event.title));return list;
    }
    public int activeCount(LocalDate date){int n=0;for(Event e:events)if(Recurrence.active(e,date,LocalDate.now()))n++;return n;}
    public Integer officialType(LocalDate d){JSONObject entry=officialEntry(d);return entry==null?null:entry.optInt("type");}
    JSONObject officialEntry(LocalDate d){JSONObject year=official.get(d.getYear());if(year==null)return null;String key=d.toString();JSONObject choices=year.optJSONObject("choices");if(choices!=null&&"later".equals(choices.optString(key))){JSONObject held=year.optJSONObject("held");return held==null?null:held.optJSONObject(key);}JSONObject days=year.optJSONObject("days");return days==null?null:days.optJSONObject(key);}
    boolean personalApplies(LocalDate d){JSONObject year=official.get(d.getYear()),choices=year==null?null:year.optJSONObject("choices");return choices==null||!"official".equals(choices.optString(d.toString()));}
    public List<LocalDate> pendingConflicts(int year){
        List<LocalDate> pending=new ArrayList<>();JSONObject calendar=official.get(year),choices=calendar==null?null:calendar.optJSONObject("choices"),days=calendar==null?null:calendar.optJSONObject("days");
        if(choices!=null&&days!=null)for(LocalDate date:new TreeSet<>(marks.keySet()))if(date.getYear()==year&&"later".equals(choices.optString(date.toString()))&&days.optJSONObject(date.toString())!=null)pending.add(date);
        return pending;
    }
    void usePersonalMark(LocalDate d){JSONObject year=official.get(d.getYear());if(year!=null)try{JSONObject choices=year.optJSONObject("choices");if(choices==null){choices=new JSONObject();year.put("choices",choices);}choices.put(d.toString(),"keep");}catch(JSONException error){throw new IllegalStateException(error);}}
    public String dayName(LocalDate d){JSONObject entry=officialEntry(d);Integer type=officialType(d);if(type!=null&&type==DayStyle.HOLIDAY)return entry.optString("name","Праздник");Mark m=marks.get(d);if(personalApplies(d)&&m!=null&&m.type==DayStyle.HOLIDAY)return m.name;if(dayType(d)==DayStyle.SHORT)return "Сокращённый рабочий день";return dayType(d)==DayStyle.WEEKEND?"Выходной день":"Рабочий день";}
    public int dayType(LocalDate d){Mark m=personalApplies(d)?marks.get(d):null;return DayStyle.type(d,officialType(d),m==null?null:m.type);}
    public void complete(Occurrence o,boolean done){if(done)o.event.completed.put(o.date,System.currentTimeMillis());else o.event.completed.remove(o.date);save();}
    public void deleteFamilies(Set<String> ids){Set<String> families=new HashSet<>();for(Event e:events)if(ids.contains(e.id))families.add(e.familyId);events.removeIf(e->families.contains(e.familyId));save();}
    public void clean(){
        LocalDate today=LocalDate.now();
        for(Event e:events)if(!e.forever){for(LocalDate d:new ArrayList<>(e.completed.keySet()))if(!Recurrence.retained(e,d,today)){e.completed.remove(d);e.suppressed.add(d);}}
        events.removeIf(e->e.repeat==Event.Repeat.NONE && !Recurrence.retained(e,e.start,today) || e.repeat==Event.Repeat.NONE && e.suppressed.contains(e.start));
    }
    public synchronized void save(){
        if(loadError!=null)throw new IllegalStateException(loadError);
        FileOutputStream out=null;
        try{out=file.startWrite();out.write(data().toString().getBytes(StandardCharsets.UTF_8));file.finishWrite(out);}catch(Exception e){if(out!=null)file.failWrite(out);throw new IllegalStateException("Не удалось сохранить данные",e);}
    }
    public JSONObject data()throws JSONException{
        JSONObject root=new JSONObject().put("schema",1).put("textScale",textScale).put("vibrationPattern",vibrationPattern).put("signalVolume",signalVolume).put("signalSound",signalSound).put("pushSound",pushSound).put("pushChannelRevision",pushChannelRevision);JSONArray arr=new JSONArray();
        for(Event e:events){JSONObject j=new JSONObject().put("id",e.id).put("familyId",e.familyId).put("title",e.title).put("description",e.description).put("start",e.start.toString()).put("time",e.time.toString()).put("repeat",e.repeat.name()).put("until",e.until==null?JSONObject.NULL:e.until.toString()).put("alarm",e.alarm).put("forever",e.forever).put("early",new JSONArray(e.earlyMinutes));
            j.put("notBefore",e.notBefore==null?JSONObject.NULL:e.notBefore.toString());JSONObject done=new JSONObject();for(Map.Entry<LocalDate,Long> x:e.completed.entrySet())done.put(x.getKey().toString(),x.getValue());j.put("completed",done);JSONArray hidden=new JSONArray();for(LocalDate d:e.suppressed)hidden.put(d.toString());j.put("suppressed",hidden);arr.put(j);}
        root.put("events",arr);JSONObject manual=new JSONObject();for(Map.Entry<LocalDate,Mark> x:marks.entrySet())manual.put(x.getKey().toString(),new JSONObject().put("type",x.getValue().type).put("name",x.getValue().name));root.put("marks",manual);
        JSONObject c=new JSONObject();for(Map.Entry<LocalDate,Integer>x:colors.entrySet())c.put(x.getKey().toString(),x.getValue());root.put("colors",c);
        JSONArray calendars=new JSONArray();for(JSONObject year:official.values())calendars.put(year);root.put("calendars",calendars);return root;
    }
    private static LocalDate date(String s){LocalDate d=LocalDate.parse(s);if(d.getYear()<2026||d.getYear()>2100)throw new IllegalArgumentException("Дата вне диапазона");return d;}
    public void read(JSONObject root,boolean merge)throws JSONException{
        if(root.getInt("schema")!=1)throw new IllegalArgumentException("Неизвестная версия резервной копии");
        JSONArray arr=root.getJSONArray("events");if(arr.length()>10000)throw new IllegalArgumentException("Слишком много событий");
        List<Event> parsed=new ArrayList<>();Set<String> unique=new HashSet<>();
        for(int i=0;i<arr.length();i++){JSONObject j=arr.getJSONObject(i);Event e=new Event();e.id=j.getString("id");e.familyId=j.getString("familyId");e.title=j.getString("title");e.description=j.getString("description");e.start=date(j.getString("start"));e.time=LocalTime.parse(j.getString("time"));if(e.time.getSecond()!=0||e.time.getNano()!=0)throw new IllegalArgumentException("Время должно содержать часы и минуты");e.repeat=Event.Repeat.valueOf(j.getString("repeat"));e.until=j.isNull("until")?null:date(j.getString("until"));e.alarm=j.getBoolean("alarm");e.forever=j.getBoolean("forever");JSONArray early=j.getJSONArray("early");for(int n=0;n<early.length();n++)e.earlyMinutes.add(early.getLong(n));
            e.notBefore=j.isNull("notBefore")?null:date(j.getString("notBefore"));JSONObject done=j.getJSONObject("completed");Iterator<String> keys=done.keys();while(keys.hasNext()){String k=keys.next();long t=done.getLong(k);if(t<0)throw new IllegalArgumentException("Ошибка времени выполнения");e.completed.put(date(k),t);}JSONArray hidden=j.getJSONArray("suppressed");for(int n=0;n<hidden.length();n++)e.suppressed.add(date(hidden.getString(n)));e.validate();if(!unique.add(e.id))throw new IllegalArgumentException("Повторяющийся идентификатор");parsed.add(e);}
        Map<LocalDate,Mark> pm=new HashMap<>();JSONObject m=root.getJSONObject("marks");Iterator<String> mk=m.keys();while(mk.hasNext()){String k=mk.next();JSONObject j=m.getJSONObject(k);int t=j.getInt("type");if(t!=DayStyle.HOLIDAY&&t!=DayStyle.SHORT)throw new IllegalArgumentException("Ошибка статуса дня");String name=j.getString("name");if(t==DayStyle.HOLIDAY&&name.trim().isEmpty())throw new IllegalArgumentException("Нет названия праздника");pm.put(date(k),new Mark(t,name));}
        Map<LocalDate,Integer> pc=new HashMap<>();JSONObject c=root.getJSONObject("colors");Iterator<String> ck=c.keys();while(ck.hasNext()){String k=ck.next();int color=c.getInt(k);int r=(color>>16)&255,g=(color>>8)&255,b=color&255;if((color>>>24)!=255||r<180||g<180||b<180)throw new IllegalArgumentException("Цвет должен быть пастельным");pc.put(date(k),color);}
        Map<Integer,JSONObject> po=new HashMap<>();JSONArray years=root.getJSONArray("calendars");for(int i=0;i<years.length();i++){JSONObject y=years.getJSONObject(i);int year=y.getInt("year");if(year<2026||year>2100||y.getString("source").trim().isEmpty()||y.getString("revision").trim().isEmpty())throw new IllegalArgumentException("Ошибка источника календаря");Instant.parse(y.getString("checkedAt"));JSONObject days=y.getJSONObject("days");Iterator<String> dk=days.keys();while(dk.hasNext()){String k=dk.next();LocalDate d=date(k);int t=days.getJSONObject(k).getInt("type");if(d.getYear()!=year||t<0||t>3)throw new IllegalArgumentException("Ошибка дня календаря");}JSONObject choices=y.optJSONObject("choices"),held=y.optJSONObject("held");if(choices!=null){Iterator<String> decisions=choices.keys();while(decisions.hasNext()){String k=decisions.next();String value=choices.getString(k);if(date(k).getYear()!=year||!Arrays.asList("keep","official","later").contains(value))throw new IllegalArgumentException("Ошибка решения конфликта");}}if(held!=null){Iterator<String> heldKeys=held.keys();while(heldKeys.hasNext()){String k=heldKeys.next();if(date(k).getYear()!=year)throw new IllegalArgumentException("Ошибка отложенной даты");if(!held.isNull(k)){int t=held.getJSONObject(k).getInt("type");if(t<0||t>3)throw new IllegalArgumentException("Ошибка отложенного статуса");}}}po.put(year,y);}
        float scale=(float)root.getDouble("textScale");if(scale!=.85f&&scale!=1f&&scale!=1.15f)throw new IllegalArgumentException("Ошибка размера текста");
        int vibration=root.has("vibrationPattern")?root.getInt("vibrationPattern"):2,volume=root.has("signalVolume")?root.getInt("signalVolume"):100;String sound=root.has("signalSound")?root.getString("signalSound"):"alarm_chime";
        ru.dharma.calendar.core.VibrationPattern.timings(vibration);if(volume<0||volume>100)throw new IllegalArgumentException("Ошибка громкости сигнала");if(!Arrays.asList("alarm_chime","signal_bell","signal_soft").contains(sound)&&!(sound.startsWith("content://")&&sound.length()<2048))throw new IllegalArgumentException("Ошибка мелодии сигнала");
        String push=root.has("pushSound")?root.getString("pushSound"):"notification_chime";int revision=root.has("pushChannelRevision")?root.getInt("pushChannelRevision"):0;
        if(!push.equals("notification_chime")&&!(push.startsWith("content://")&&push.length()<2048))throw new IllegalArgumentException("Ошибка мелодии PUSH");
        if(revision<0)throw new IllegalArgumentException("Ошибка настроек PUSH");
        // All fields validated before mutation.
        if(!merge){events.clear();marks.clear();colors.clear();official.clear();textScale=scale;vibrationPattern=vibration;signalVolume=volume;signalSound=sound;pushSound=push;pushChannelRevision=revision;}
        for(Event e:parsed)if(find(e.id)==null)events.add(e);
        for(Map.Entry<LocalDate,Mark>x:pm.entrySet())marks.putIfAbsent(x.getKey(),x.getValue());for(Map.Entry<LocalDate,Integer>x:pc.entrySet())colors.putIfAbsent(x.getKey(),x.getValue());for(Map.Entry<Integer,JSONObject>x:po.entrySet())official.putIfAbsent(x.getKey(),x.getValue());
    }
    public String backup()throws Exception{String payload=data().toString();return new JSONObject().put("format","dharma-calendar-backup").put("payload",payload).put("sha256",hash(payload)).toString(2);}
    public static JSONObject verifyBackup(String text)throws Exception{JSONObject j=new JSONObject(text);if(!j.getString("format").equals("dharma-calendar-backup"))throw new IllegalArgumentException("Это не резервная копия календаря");String payload=j.getString("payload");if(!MessageDigest.isEqual(hash(payload).getBytes(StandardCharsets.US_ASCII),j.getString("sha256").getBytes(StandardCharsets.US_ASCII)))throw new IllegalArgumentException("Файл повреждён: контрольная сумма не совпадает");return new JSONObject(payload);}
    private static String hash(String s)throws Exception{byte[] bytes=MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));StringBuilder b=new StringBuilder();for(byte x:bytes)b.append(String.format(Locale.ROOT,"%02x",x&255));return b.toString();}
    public void restore(JSONObject root,boolean merge)throws Exception{
        JSONObject previous=data();String previousError=loadError;
        try{read(root,merge);loadError=null;clean();save();}catch(Exception e){read(previous,false);loadError=previousError;throw e;}
    }
}


