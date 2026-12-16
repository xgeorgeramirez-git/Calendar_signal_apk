package ru.dharma.calendar;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import org.json.*;
import java.time.*;
import java.util.*;
import ru.dharma.calendar.core.*;

public final class Scheduler {
    private Scheduler(){}
    static String key(String id,LocalDate d){return id+"/"+d;}
    static boolean stopped(Context c,String id,LocalDate d){return c.getSharedPreferences("alarm-stop",0).getBoolean(key(id,d),false);}
    public static void stop(Context c,String id,LocalDate d){
        String occurrence=key(id,d);c.getSharedPreferences("alarm-stop",0).edit().putBoolean(occurrence,true).commit();
        AlarmService.closeScreen(c,occurrence);
        if(occurrence.equals(c.getSharedPreferences("alarm-active",0).getString("key",""))){c.getSharedPreferences("alarm-active",0).edit().remove("key").remove("expiresAt").remove("title").remove("description").commit();c.stopService(new Intent(c,AlarmService.class));((NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(9);((NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(10);}
        ((NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(occurrence,2);new SchedulerTask(c).run();
    }
    public static class SchedulerTask implements Runnable {
        final Context context;public SchedulerTask(Context c){context=c.getApplicationContext();}
        public void run(){reschedule(context);}
    }
    public static synchronized void reschedule(Context c){
        AlarmManager manager=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        android.content.SharedPreferences prefs=c.getSharedPreferences("schedule",0);
        Set<String> old=prefs.getStringSet("uris",Collections.emptySet());
        for(String s:old){Intent i=new Intent(c,SignalReceiver.class).setData(Uri.parse(s));PendingIntent p=PendingIntent.getBroadcast(c,0,i,PendingIntent.FLAG_NO_CREATE|PendingIntent.FLAG_IMMUTABLE);if(p!=null){manager.cancel(p);p.cancel();}}
        Repository repo=new Repository(c);if(repo.loadError!=null)return;
        repo.clean();Instant now=Instant.now();ZoneId zone=ZoneId.systemDefault();Set<String> uris=new HashSet<>();
        for(Event e:repo.events){
            long max=e.earlyMinutes.stream().mapToLong(Long::longValue).max().orElse(0);
            LocalDate from=LocalDate.now().minusDays(1);LocalDate to=LocalDate.now().plusDays(Math.min(27500,max/1440+367));
            Map<String,Candidate> next=new HashMap<>();
            for(LocalDate d:Recurrence.dates(e,from,to)){
                if(e.completed.containsKey(d))continue;
                Instant at=d.atTime(e.time).atZone(zone).toInstant();
                if(e.alarm){if(!stopped(c,e.id,d))for(int attempt=0;attempt<3;attempt++)offer(next,"alarm"+attempt,new Candidate(d,at.plusSeconds(attempt*1800L),"alarm",attempt),now);}
                else offer(next,"push",new Candidate(d,at,"push",0),now);
                for(long m:e.earlyMinutes)offer(next,"early"+m,new Candidate(d,at.minusSeconds(m*60),"early",m),now);
                if(next.size()>=e.earlyMinutes.size()+(e.alarm?3:1))break;
            }
            for(Candidate n:next.values())schedule(c,manager,e.id,n.date,n.when,n.kind,n.value,uris);
        }
        schedule(c,manager,"maintenance",LocalDate.now().plusDays(1),LocalDate.now().plusDays(1).atStartOfDay(zone).toInstant(),"maintenance",0,uris);
        prefs.edit().putStringSet("uris",uris).apply();
    }
    static final class Candidate {LocalDate date;Instant when;String kind;long value;Candidate(LocalDate d,Instant t,String k,long v){date=d;when=t;kind=k;value=v;}}
    static void offer(Map<String,Candidate> next,String k,Candidate n,Instant now){if(n.when.isAfter(now)&&(!next.containsKey(k)||n.when.isBefore(next.get(k).when)))next.put(k,n);}
    static void schedule(Context c,AlarmManager a,String id,LocalDate date,Instant at,String kind,long value,Set<String> uris){
        String uri="calendar://signal/"+Uri.encode(id)+"/"+date+"/"+kind+"/"+value;uris.add(uri);
        Intent i=new Intent(c,SignalReceiver.class).setData(Uri.parse(uri)).putExtra("id",id).putExtra("date",date.toString()).putExtra("kind",kind).putExtra("value",value);
        PendingIntent p=PendingIntent.getBroadcast(c,0,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        try{if(Build.VERSION.SDK_INT<31||a.canScheduleExactAlarms()){
            if("alarm".equals(kind)){PendingIntent show=PendingIntent.getActivity(c,0,detailIntent(c,id,date),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);a.setAlarmClock(new AlarmManager.AlarmClockInfo(at.toEpochMilli(),show),p);}
            else a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at.toEpochMilli(),p);
        }else a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at.toEpochMilli(),p);}catch(SecurityException ex){a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at.toEpochMilli(),p);}
    }
    public static boolean notificationAllowed(Context c){return Build.VERSION.SDK_INT<33||c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;}
    static final String PUSH_CHANNEL="reminders-v7-2",VIBRATION_CHANNEL="vibration-v6-2";
    static android.media.AudioAttributes notificationAttributes(){return new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build();}
    static Uri soundUri(Context c,String name){return Uri.parse("android.resource://"+c.getPackageName()+"/raw/"+name);}
    static Uri notificationSound(Context c){return NotificationSoundProvider.uri(c);}
    static SignalPolicy.Mode signalMode(Context c){NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);android.media.AudioManager am=(android.media.AudioManager)c.getSystemService(Context.AUDIO_SERVICE);return SignalPolicy.mode(nm.getCurrentInterruptionFilter(),am.getRingerMode());}
    static String pushChannel(Context c){return pushChannel(signalMode(c),new Repository(c));}
    static String pushChannel(SignalPolicy.Mode mode,int pattern){if(mode==SignalPolicy.Mode.QUIET)return "quiet";return (mode==SignalPolicy.Mode.VIBRATION?"vibration-v6-":"reminders-v7-")+pattern;}
    static String pushChannel(SignalPolicy.Mode mode,Repository settings){String id=pushChannel(mode,settings.vibrationPattern);return mode==SignalPolicy.Mode.QUIET||settings.pushChannelRevision==0?id:id+"-r"+settings.pushChannelRevision;}
    public static void channels(Context c){
        NotificationManager m=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        Repository settings=new Repository(c);int pattern=settings.vibrationPattern;long[] vibration=VibrationPattern.timings(pattern);
        // A new profile repairs immutable silent defaults from older builds.
        // Preserve explicit system sound/importance choices, not app-created
        // muted defaults; never reset a profile already created by this build.
        String pushId=pushChannel(SignalPolicy.Mode.SOUND_AND_VIBRATION,settings);
        NotificationChannel old=m.getNotificationChannel("reminders-v6-"+pattern+(settings.pushChannelRevision==0?"":"-r"+settings.pushChannelRevision));if(old==null&&settings.pushChannelRevision==0)old=m.getNotificationChannel("reminders-v5-"+pattern);
        createPushChannel(c,m,pushId,old,vibration);
        NotificationChannel quiet=new NotificationChannel("quiet","Напоминания без звука",NotificationManager.IMPORTANCE_HIGH);quiet.setSound(null,null);quiet.enableVibration(false);m.createNotificationChannel(quiet);
        NotificationChannel silent=new NotificationChannel(pushChannel(SignalPolicy.Mode.VIBRATION,settings),"Напоминания — вибрация",NotificationManager.IMPORTANCE_HIGH);silent.setSound(null,notificationAttributes());silent.enableVibration(true);silent.setVibrationPattern(vibration);m.createNotificationChannel(silent);
        NotificationChannel alarm=new NotificationChannel("alarms","Напоминание",NotificationManager.IMPORTANCE_HIGH);alarm.setSound(null,null);alarm.enableVibration(false);m.createNotificationChannel(alarm);
    }
    static void createPushChannel(Context c,NotificationManager m,String pushId,NotificationChannel old,long[] vibration){
        if(m.getNotificationChannel(pushId)!=null)return;
        int importance=old!=null&&(old.getImportance()==NotificationManager.IMPORTANCE_NONE||Build.VERSION.SDK_INT>=29&&old.hasUserSetImportance())?old.getImportance():NotificationManager.IMPORTANCE_HIGH;
        NotificationChannel push=new NotificationChannel(pushId,"Напоминания — звук и вибрация",importance);
        Repository settings=new Repository(c);Uri sound=settings.pushSound.equals("notification_chime")?notificationSound(c):Uri.parse(settings.pushSound);
        if(old!=null&&Build.VERSION.SDK_INT>=30&&old.hasUserSetSound())sound=old.getSound();
        push.setSound(sound,notificationAttributes());push.setVibrationPattern(vibration);push.enableVibration(true);push.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);m.createNotificationChannel(push);
    }
    static Intent detailIntent(Context c,String id,LocalDate date){return new Intent(c,MainActivity.class).setData(Uri.parse("calendar://detail/"+Uri.encode(id)+"/"+date)).putExtra("id",id).putExtra("date",date.toString());}
    static void alarmFallback(Context c,Event e,LocalDate date){
        channels(c);if(!notificationAllowed(c))return;
        Intent source=new Intent().putExtra("id",e.id).putExtra("date",date.toString()).putExtra("title",e.title).putExtra("description",e.description).putExtra("expiresAt",System.currentTimeMillis()+60000);
        PendingIntent open=PendingIntent.getActivity(c,0,AlarmService.screenIntent(c,source),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Intent dismissed=new Intent(c,SignalReceiver.class).setData(Uri.parse("calendar://dismiss-fallback/"+Uri.encode(e.id)+"/"+date)).putExtra("id",e.id).putExtra("date",date.toString()).putExtra("kind","stop");
        PendingIntent stop=PendingIntent.getBroadcast(c,0,dismissed,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(c,pushChannel(c)).setDeleteIntent(stop).setSubText("Напоминание").setSmallIcon(R.drawable.ic_notification_reminder).setContentTitle(e.title).setContentText(e.description).setStyle(new Notification.BigTextStyle().bigText(e.description)).setOngoing(true).setAutoCancel(false).setTimeoutAfter(60000).setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC).setContentIntent(open).setFullScreenIntent(open,true).build();
        ((NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE)).notify(key(e.id,date),2,n);
    }
    public static void push(Context c,Event e,LocalDate date,boolean early){
        channels(c);if(!notificationAllowed(c))return;
        android.media.AudioManager audio=(android.media.AudioManager)c.getSystemService(Context.AUDIO_SERVICE);NotificationManager m=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        String channel=pushChannel(c);
        PendingIntent open=PendingIntent.getActivity(c,0,detailIntent(c,e.id,date),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Intent done=new Intent(c,SignalReceiver.class).setData(Uri.parse("calendar://done/"+Uri.encode(e.id)+"/"+date)).putExtra("id",e.id).putExtra("date",date.toString()).putExtra("kind","done");
        PendingIntent complete=PendingIntent.getBroadcast(c,0,done,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        String description=e.description==null?"":e.description;
        Notification n=new Notification.Builder(c,channel).setSmallIcon(R.drawable.ic_dharma).setContentTitle(e.title).setContentText(description).setStyle(new Notification.BigTextStyle().bigText(description)).setSubText("Напоминание").setVisibility(Notification.VISIBILITY_PUBLIC).setContentIntent(open).setAutoCancel(true).addAction(new Notification.Action.Builder(null,"Выполнено",complete).build()).build();
        m.cancel(key(e.id,date),1);m.notify(key(e.id,date),1,n);
        NotificationChannel actual=m.getNotificationChannel(channel);String diagnostic="Последний PUSH: "+(early?"предварительный":"основной")+" · "+(signalMode(c)==SignalPolicy.Mode.QUIET?"Не беспокоить":signalMode(c)==SignalPolicy.Mode.VIBRATION?"Беззвучный режим":"Обычный режим")+"\nКанал: "+(actual==null?"недоступен":actual.getName())+"\nЗвук: "+(actual!=null&&actual.getSound()!=null?"включён":"выключен")+" · вибрация: "+(actual!=null&&actual.shouldVibrate()?"включена":"выключена");c.getSharedPreferences("push-output",0).edit().putString("status",diagnostic).putLong("at",System.currentTimeMillis()).apply();
    }
}
