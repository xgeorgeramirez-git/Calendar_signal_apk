package ru.dharma.calendar;

import android.content.*;
import android.app.*;
import java.time.*;
import ru.dharma.calendar.core.*;

public class SignalReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){
        String kind=i.getStringExtra("kind");if(kind==null)return;
        if("maintenance".equals(kind)){Repository data=new Repository(c);if(data.loadError==null){data.clean();data.save();}asyncReschedule(c);return;}
        LocalDate d;try{d=LocalDate.parse(i.getStringExtra("date"));}catch(Exception ex){return;}
        if("stop".equals(kind)){Scheduler.stop(c,i.getStringExtra("id"),d);return;}
        Repository repo=new Repository(c);Event e=repo.find(i.getStringExtra("id"));if(e==null)return;
        if("done".equals(kind)){repo.complete(new Repository.Occurrence(e,d),true);Scheduler.stop(c,e.id,d);((NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(Scheduler.key(e.id,d),1);return;}
        if(!Recurrence.occurs(e,d)||e.completed.containsKey(d))return;
        if("alarm".equals(kind)&&!Scheduler.stopped(c,e.id,d)){
            Intent service=new Intent(c,AlarmService.class).putExtra("id",e.id).putExtra("date",d.toString()).putExtra("title",e.title).putExtra("description",e.description);
            try{c.startForegroundService(service);}catch(RuntimeException ex){c.getSharedPreferences("alarm-output",0).edit().putString("error","Android отказал в запуске сигнала: "+ex.getClass().getSimpleName()).apply();Scheduler.alarmFallback(c,e,d);}
        }else if("push".equals(kind)||"early".equals(kind))Scheduler.push(c,e,d,"early".equals(kind));
        asyncReschedule(c);
    }
    private void asyncReschedule(Context c){PendingResult pending=goAsync();new Thread(()->{try{Scheduler.reschedule(c);}finally{pending.finish();}}).start();}
}
