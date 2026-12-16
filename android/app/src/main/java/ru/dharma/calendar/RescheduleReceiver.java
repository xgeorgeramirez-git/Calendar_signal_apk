package ru.dharma.calendar;
import android.content.*;
public class RescheduleReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){PendingResult result=goAsync();new Thread(()->{try{Scheduler.reschedule(c);}finally{result.finish();}}).start();}
}
