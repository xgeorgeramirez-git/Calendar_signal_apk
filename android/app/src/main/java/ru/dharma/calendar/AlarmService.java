package ru.dharma.calendar;

import android.app.*;
import android.content.*;
import android.os.*;
import java.time.LocalDate;

/** Owns signal output; each displayed screen has the same occurrence identity. */
public class AlarmService extends Service {
    static final String CLOSED="ru.dharma.calendar.SIGNAL_CLOSED";
    private Intent current;
    static final int NOTICE_ID=9;
    private AlarmOutput output;private PowerManager.WakeLock wake;private String activeKey;
    private final Handler handler=new Handler(Looper.getMainLooper());
    static Intent screenIntent(Context c,Intent source){
        String id=source.getStringExtra("id"),date=source.getStringExtra("date");
        return new Intent(c,AlarmActivity.class).putExtras(source).setData(android.net.Uri.parse("calendar://alarm/"+android.net.Uri.encode(id)+"/"+date)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
    }
    static Intent activeIntent(Context c){
        android.content.SharedPreferences prefs=c.getSharedPreferences("alarm-active",0);String key=prefs.getString("key","");int split=key.lastIndexOf('/');
        if(split<1||prefs.getLong("expiresAt",0)<=System.currentTimeMillis())return null;
        String id=key.substring(0,split),date=key.substring(split+1);try{if(Scheduler.stopped(c,id,LocalDate.parse(date)))return null;}catch(Exception invalid){return null;}
        return new Intent().putExtra("id",id).putExtra("date",date).putExtra("title",prefs.getString("title","Напоминание")).putExtra("description",prefs.getString("description","")).putExtra("expiresAt",prefs.getLong("expiresAt",0));
    }
    static void closeScreen(Context c,String key){AlarmActivity.closeOccurrence(key);c.sendBroadcast(new Intent(CLOSED).setPackage(c.getPackageName()).putExtra("key",key));}
    @Override public int onStartCommand(Intent i,int flags,int startId){
        if(i==null){stopSelf();return START_NOT_STICKY;}
        String id=i.getStringExtra("id"),date=i.getStringExtra("date");
        try{if(id==null||Scheduler.stopped(this,id,LocalDate.parse(date))){if(activeKey==null)stopSelf(startId);return START_NOT_STICKY;}}catch(Exception invalid){if(activeKey==null)stopSelf(startId);return START_NOT_STICKY;}
        String next=id+"/"+date;
        if(next.equals(activeKey)&&active())return START_NOT_STICKY;
        if(activeKey!=null&&!activeKey.equals(next))closeScreen(this,activeKey);
        current=new Intent(i);activeKey=next;long expires=System.currentTimeMillis()+60000;i.putExtra("expiresAt",expires);current.putExtra("expiresAt",expires);
        getSharedPreferences("alarm-active",0).edit().putString("key",activeKey).putLong("expiresAt",expires).putString("title",i.getStringExtra("title")).putString("description",i.getStringExtra("description")).commit();
        Scheduler.channels(this);
        releaseSound();
        startForeground(NOTICE_ID,notification());
        if(wake!=null&&wake.isHeld())wake.release();wake=((PowerManager)getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"calendar:signal-minute");wake.acquire(65000);
        AlarmOutput started=new AlarmOutput(this);output=started;started.onFocusLost=()->{if(output==started&&active())getSharedPreferences("alarm-output",0).edit().putBoolean("soundStarted",false).putString("error",started.error).apply();};started.start(Scheduler.signalMode(this));
        getSharedPreferences("alarm-output",0).edit().putBoolean("soundStarted",output.isPlaying()).putBoolean("vibrationRequested",output.vibrationRequested).putString("error",output.error).apply();
        handler.removeCallbacksAndMessages(null);handler.postDelayed(this::stopSelf,Math.max(0,expires-System.currentTimeMillis()));
        return START_NOT_STICKY;
    }
    private boolean active(){return current!=null&&current.getLongExtra("expiresAt",0)>System.currentTimeMillis()&&activeKey!=null&&activeKey.equals(getSharedPreferences("alarm-active",0).getString("key",""));}
    private Notification notification(){
        PendingIntent open=PendingIntent.getActivity(this,0,screenIntent(this,current),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        String id=current.getStringExtra("id"),date=current.getStringExtra("date"),description=current.getStringExtra("description");if(description==null)description="";
        Intent dismissed=new Intent(this,SignalReceiver.class).setData(android.net.Uri.parse("calendar://dismiss-signal/"+android.net.Uri.encode(id)+"/"+date)).putExtra("id",id).putExtra("date",date).putExtra("kind","stop");
        PendingIntent stop=PendingIntent.getBroadcast(this,0,dismissed,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder=new Notification.Builder(this,"alarms").setSmallIcon(R.drawable.ic_notification_reminder).setContentTitle(current.getStringExtra("title")).setContentText(description.isEmpty()?"Напоминание — нажмите, чтобы открыть":description).setSubText("Напоминание").setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(true).setAutoCancel(false).setOnlyAlertOnce(true).setContentIntent(open).setDeleteIntent(stop).setColorized(false);
        if(Build.VERSION.SDK_INT>=31)builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        builder.setFullScreenIntent(open,true);
        builder.setStyle(new Notification.BigTextStyle().bigText(description));
        Notification n=builder.build();n.flags|=Notification.FLAG_NO_CLEAR;return n;
    }
    private void releaseSound(){if(output!=null){output.stop();output=null;}}
    @Override public void onDestroy(){handler.removeCallbacksAndMessages(null);releaseSound();if(wake!=null&&wake.isHeld())wake.release();if(activeKey!=null){closeScreen(this,activeKey);if(activeKey.equals(getSharedPreferences("alarm-active",0).getString("key","")))getSharedPreferences("alarm-active",0).edit().remove("key").remove("expiresAt").remove("title").remove("description").commit();}getSharedPreferences("alarm-output",0).edit().putBoolean("soundStarted",false).putBoolean("vibrationRequested",false).apply();stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
    @Override public IBinder onBind(Intent i){return null;}
}
