package ru.dharma.calendar;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.time.*;

public class AlarmActivity extends Activity {
    // Keep an in-process closing path for a stopped/backgrounded signal window.
    // Android may delay delivery of context-registered broadcasts to cached UIs.
    private static java.lang.ref.WeakReference<AlarmActivity> currentScreen=new java.lang.ref.WeakReference<>(null);
    static void closeOccurrence(String key){
        AlarmActivity screen=currentScreen.get();
        if(screen!=null)screen.handler.post(()->{
            // A later occurrence may already have replaced this singleTask Activity.
            if(key.equals(screen.occurrenceKey)&&!screen.isFinishing())screen.closeScreen();
        });
    }
    private boolean receiverRegistered;
    private String occurrenceKey;private long expiresAt;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final BroadcastReceiver timeout=new BroadcastReceiver(){public void onReceive(Context c,Intent i){if(occurrenceKey!=null&&occurrenceKey.equals(i.getStringExtra("key")))closeScreen();}};
    private void closeScreen(){handler.removeCallbacksAndMessages(null);finishAndRemoveTask();}
    private boolean stopped(){try{return Scheduler.stopped(this,getIntent().getStringExtra("id"),LocalDate.parse(getIntent().getStringExtra("date")))||System.currentTimeMillis()>=expiresAt;}catch(Exception invalid){return true;}}
    @Override protected void onResume(){super.onResume();if(stopped())closeScreen();}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);handler.removeCallbacksAndMessages(null);setIntent(intent);renderSignal();}
    @Override public void onCreate(Bundle state){super.onCreate(state);currentScreen=new java.lang.ref.WeakReference<>(this);if(Build.VERSION.SDK_INT>=27){setShowWhenLocked(true);setTurnScreenOn(true);}else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED|WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        renderSignal();
        IntentFilter filter=new IntentFilter(AlarmService.CLOSED);if(Build.VERSION.SDK_INT>=33)registerReceiver(timeout,filter,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(timeout,filter);receiverRegistered=true;
    }
    private void renderSignal(){
        occurrenceKey=getIntent().getStringExtra("id")+"/"+getIntent().getStringExtra("date");expiresAt=getIntent().getLongExtra("expiresAt",System.currentTimeMillis()+60000);
        if(stopped()){closeScreen();return;}handler.postDelayed(this::closeScreen,Math.max(0,expiresAt-System.currentTimeMillis()));
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setGravity(Gravity.CENTER);root.setPadding(dp(24),dp(24),dp(24),dp(24));root.setBackgroundColor(0xFFF7F8FA);
        root.setOnApplyWindowInsetsListener((v,insets)->{root.setPadding(dp(24),insets.getSystemWindowInsetTop()+dp(24),dp(24),insets.getSystemWindowInsetBottom()+dp(24));return insets;});
        float textScale=new Repository(this).textScale;LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setGravity(Gravity.CENTER);content.setPadding(0,dp(20),0,dp(20));ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.ic_alarm);icon.setContentDescription("Значок сигнала");content.addView(icon,new LinearLayout.LayoutParams(dp(116),dp(116)));TextView label=new TextView(this);label.setText("Напоминание");label.setTextColor(0xFF62768C);label.setTextSize(16*textScale);label.setGravity(Gravity.CENTER);label.setPadding(0,dp(18),0,dp(12));content.addView(label);
        TextView title=new TextView(this);title.setText(getIntent().getStringExtra("title"));title.setTextSize(26*textScale);title.setTypeface(null,android.graphics.Typeface.BOLD);title.setTextColor(0xFF304350);title.setGravity(Gravity.CENTER);content.addView(title,new LinearLayout.LayoutParams(-1,-2));TextView description=new TextView(this);description.setText(getIntent().getStringExtra("description"));description.setTextSize(17*textScale);description.setTextColor(0xFF304350);description.setGravity(Gravity.CENTER);description.setPadding(0,dp(16),0,0);description.setContentDescription("Описание сигнала");content.addView(description,new LinearLayout.LayoutParams(-1,-2));TextView hint=new TextView(this);hint.setText("Сигнал выключится через 1 минуту");hint.setTextSize(14*textScale);hint.setTextColor(0xFF62768C);hint.setGravity(Gravity.CENTER);hint.setPadding(0,dp(18),0,0);content.addView(hint);ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(content,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        Button stop=new Button(this);stop.setText("Выключить");stop.setAllCaps(false);stop.setSingleLine(true);stop.setTextSize(22*textScale);stop.setTextColor(android.graphics.Color.WHITE);stop.setGravity(Gravity.CENTER);stop.setIncludeFontPadding(false);stop.setMinHeight(dp(64));stop.setMinimumHeight(dp(64));stop.setStateListAnimator(null);stop.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_power,0,0,0);stop.setCompoundDrawablePadding(dp(12));android.graphics.drawable.GradientDrawable background=new android.graphics.drawable.GradientDrawable();background.setColor(0xFF4C92E9);background.setCornerRadius(dp(22));stop.setBackground(background);stop.setPadding(dp(24),dp(14),dp(24),dp(14));root.addView(stop,new LinearLayout.LayoutParams(-1,-2));stop.setOnClickListener(v->{Scheduler.stop(this,getIntent().getStringExtra("id"),LocalDate.parse(getIntent().getStringExtra("date")));closeScreen();});setContentView(root);

    }
    @Override public void onBackPressed(){/* The single stop control dismisses the alarm. */}
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    @Override public void onDestroy(){handler.removeCallbacksAndMessages(null);if(receiverRegistered)unregisterReceiver(timeout);if(currentScreen.get()==this)currentScreen.clear();super.onDestroy();}
}
