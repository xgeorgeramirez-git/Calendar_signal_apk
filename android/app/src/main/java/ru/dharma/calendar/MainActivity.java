package ru.dharma.calendar;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.*;
import java.util.*;
import ru.dharma.calendar.core.*;

public class MainActivity extends Activity {
    static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd.MM.uuuu").withResolverStyle(ResolverStyle.STRICT);
    static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT);
    static final String[] REPEATS={"Без повторения","Ежедневно","Еженедельно","Ежемесячно","Ежегодно"};
    Repository repo;LinearLayout root,body;int tab=0,scale=1,managerYear=LocalDate.now().getYear(),section=0;YearMonth first=YearMonth.now();String query="";boolean allYears;Set<String> selection=new HashSet<>();int listLimit=300;
    LinearLayout monthReminderList;int monthReminderLimit=300;
    Editor editor;Dialog dayDialog;final Handler handler=new Handler(Looper.getMainLooper());LocalDate renderedDay=LocalDate.now();String backupText;boolean calendarLoading;AlarmOutput soundPreview;String renderedSignal="";AlertDialog soundDialog;LinearLayout soundPanel;ScrollView soundScroll;
    @Override public void onCreate(Bundle state){super.onCreate(state);repo=new Repository(this);getWindow().setStatusBarColor(SURFACE);getWindow().setNavigationBarColor(SURFACE);
        render();if(repo.loadError!=null)message(repo.loadError);
        if(state!=null){first=YearMonth.parse(state.getString("month",first.toString()));scale=state.getInt("scale",1);tab=state.getInt("tab",0);managerYear=state.getInt("managerYear",managerYear);section=state.getInt("section",0);query=state.getString("query","");allYears=state.getBoolean("allYears",false);render();String draft=state.getString("draft");if(draft!=null)try{JSONObject j=new JSONObject(draft);Event original=repo.find(j.optString("original"));openEditor(original,LocalDate.parse(j.getString("occurrence")),j.getBoolean("only"));editor.restore(j);}catch(Exception ex){message("Не удалось восстановить незавершённый ввод");}}
        handleIntent(getIntent());handler.post(tick);handler.post(signalTick);
    }
    final Runnable tick=new Runnable(){public void run(){LocalDate now=LocalDate.now();if(!now.equals(renderedDay)){renderedDay=now;repo=new Repository(MainActivity.this);if(editor==null)render();schedule();}if(editor==null&&monthReminderList!=null)refreshMonthRowStyles();handler.postDelayed(this,30000);}};
    final Runnable signalTick=new Runnable(){public void run(){Intent active=AlarmService.activeIntent(MainActivity.this);String key=active==null?"":active.getStringExtra("id")+"/"+active.getStringExtra("date");if(editor==null&&!key.equals(renderedSignal))render();handler.postDelayed(this,1000);}};
    @Override protected void onResume(){super.onResume();if(repo!=null&&editor==null){repo=new Repository(this);if(repo.loadError==null){repo.clean();repo.save();}render();schedule();refreshSoundSettings();}}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);if(soundPreview!=null)soundPreview.stop();super.onDestroy();}
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);handleIntent(i);}
    void handleIntent(Intent i){String id=i.getStringExtra("id"),date=i.getStringExtra("date");if(id!=null&&date!=null){Event e=repo.find(id);if(e!=null)try{showEvent(new Repository.Occurrence(e,LocalDate.parse(date)));}catch(Exception ignored){}i.removeExtra("id");i.removeExtra("date");}}
    @Override protected void onSaveInstanceState(Bundle s){super.onSaveInstanceState(s);s.putString("month",first.toString());s.putInt("scale",scale);s.putInt("tab",tab);s.putInt("managerYear",managerYear);s.putInt("section",section);s.putString("query",query);s.putBoolean("allYears",allYears);if(editor!=null)try{s.putString("draft",editor.draft().toString());}catch(Exception ignored){}}
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView text(String value,float size){TextView t=new TextView(this);t.setText(value);t.setTextColor(0xFF172540);t.setTextSize(size*repo.textScale);t.setPadding(dp(4),dp(4),dp(4),dp(4));return t;}
    static final int ACCENT = 0xFF216BD4;
    private static final int SOFT = 0xFFE5F0FF;
    private static final int SURFACE = 0xFFF1F5FA;

    private void touchFeedback(View view, int radius) {
        GradientDrawable mask = background(Color.WHITE);
        mask.setCornerRadius(dp(radius));
        view.setForeground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x24216BD4), null, mask));
    }

    Button button(String label,Runnable action){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(14*repo.textScale);b.setTextColor(0xFF536B8B);b.setStateListAnimator(null);b.setElevation(0);b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);b.setGravity(Gravity.CENTER);b.setPadding(dp(10),dp(8),dp(10),dp(8));b.setBackground(outline(Color.WHITE,14));touchFeedback(b,14);b.setOnClickListener(v->action.run());return b;}
    void weighted(LinearLayout row,View v){row.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    GradientDrawable background(int color){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(16));return g;}
    GradientDrawable outline(int color,float radius){GradientDrawable g=background(color);g.setCornerRadius(dp(radius));g.setStroke(dp(1),0xFFE3EAF4);return g;}
    Button plainButton(String label,Runnable action){Button b=button(label,action);b.setBackgroundColor(Color.TRANSPARENT);return b;}
    ImageButton calendarArrow(boolean next,String description,Runnable action){ImageButton b=new ImageButton(this);b.setImageResource(next?R.drawable.ic_chevron_right:R.drawable.ic_chevron_left);b.setScaleType(ImageView.ScaleType.CENTER);b.setPadding(0,0,0,0);b.setMinimumWidth(0);b.setMinimumHeight(0);b.setBackground(new android.graphics.drawable.InsetDrawable(background(SURFACE),dp(4)));b.setColorFilter(ACCENT);touchFeedback(b,16);b.setContentDescription(description);b.setOnClickListener(v->action.run());return b;}
    Button primaryButton(String label,Runnable action){Button b=button(label,action);b.setBackground(background(ACCENT));b.setTextColor(Color.WHITE);b.setTypeface(null,Typeface.BOLD);return b;}
    TextView centeredText(String label,float size){TextView t=text(label,size);t.setGravity(Gravity.CENTER);return t;}
    LinearLayout card(LinearLayout parent,String title){LinearLayout c=column();c.setPadding(dp(14),dp(12),dp(14),dp(12));c.setBackground(outline(Color.WHITE,16));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(4),0,dp(4));parent.addView(c,p);if(!title.isEmpty()){TextView h=text(title,16);h.setTypeface(null,Typeface.BOLD);c.addView(h);}return c;}
    void message(String s){new AlertDialog.Builder(this).setMessage(s).setPositiveButton("Понятно",null).show();}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void schedule(){new Thread(()->{try{Scheduler.reschedule(this);}catch(Exception ex){handler.post(()->toast("Не удалось перепланировать сигналы"));}}).start();}
    void persist(){try{repo.save();schedule();}catch(Exception e){message(e.getMessage());}}
    void render(){if(editor!=null)return;monthReminderList=null;root=column();root.setClipToPadding(false);root.setBackgroundColor(SURFACE);root.setPadding(dp(16),dp(8),dp(16),0);
        root.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets sys=Build.VERSION.SDK_INT>=30?insets.getInsets(WindowInsets.Type.systemBars()):null;int top=sys==null?insets.getSystemWindowInsetTop():sys.top,bottom=sys==null?insets.getSystemWindowInsetBottom():sys.bottom;root.setPadding(dp(16),top+dp(8),dp(16),bottom);return insets;});
        appHeader();activeSignalControls();body=column();root.addView(body,new LinearLayout.LayoutParams(-1,0,1));bottomNavigation();setContentView(root);
        if(tab==0)calendar();else if(tab==1)manager();else settings();
    }
    void switchTab(int index){if(editor!=null){onBackPressed();return;}if(index==tab)return;tab=index;selection.clear();render();}
    void appHeader(){
        LinearLayout header=row();header.setPadding(dp(4),dp(2),dp(6),dp(2));header.setBackgroundColor(Color.TRANSPARENT);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.ic_dharma);logo.setContentDescription("DHARMA");header.addView(logo,new LinearLayout.LayoutParams(dp(35),dp(35)));
        TextView title=text(new String[]{"Календарь","Напоминания","Настройки"}[tab],16.1f);title.setTypeface(null,Typeface.BOLD);title.setPadding(dp(12),dp(4),dp(4),dp(4));weighted(header,title);
        if(tab==0){Button today=button("Сегодня",()->{first=YearMonth.now();scale=1;render();});today.setBackground(background(SOFT));today.setTextColor(ACCENT);today.setTypeface(null,Typeface.BOLD);today.setTextSize(13*repo.textScale);today.setSingleLine(true);today.setIncludeFontPadding(false);today.setPadding(dp(8),dp(6),dp(8),dp(6));today.setMinWidth((int)Math.ceil(today.getPaint().measureText("Сегодня"))+dp(16));today.setContentDescription("Открыть сегодняшний месяц");header.addView(today,new LinearLayout.LayoutParams(-2,dp(48)));Button add=primaryButton("+",()->openEditor(null,LocalDate.now(),false));add.setContentDescription("Добавить напоминание на сегодня");add.setTextSize(25);add.setPadding(0,0,0,0);GradientDrawable circle=background(ACCENT);circle.setCornerRadius(dp(14));add.setBackground(circle);LinearLayout.LayoutParams addParams=new LinearLayout.LayoutParams(dp(48),dp(48));addParams.setMargins(dp(6),0,0,0);header.addView(add,addParams);}
        root.addView(header,new LinearLayout.LayoutParams(-1,-2));
    }
    void bottomNavigation(){
        LinearLayout panel=column();
        panel.setBackgroundColor(Color.WHITE);
        panel.setPadding(0,dp(1),0,0);
        LinearLayout items=row();
        String[] labels={"Календарь","Напоминания","Настройки"};
        int[] icons={R.drawable.ic_calendar,R.drawable.ic_reminders,R.drawable.ic_settings};
        for(int n=0;n<labels.length;n++){
            final int target=n;boolean selected=tab==n;
            LinearLayout item=column();item.setGravity(Gravity.CENTER);item.setPadding(0,dp(4),0,dp(4));
            touchFeedback(item,18);

            item.setClickable(true);item.setFocusable(true);item.setSelected(selected);item.setContentDescription("Раздел: "+labels[n]);
            item.setOnClickListener(v->switchTab(target));
            ImageView icon=new ImageView(this);icon.setImageResource(icons[n]);icon.setColorFilter(selected?ACCENT:0xFF718096);icon.setPadding(dp(14),dp(3),dp(14),dp(3));
            if(selected)icon.setBackground(background(SOFT));
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams iconParams=new LinearLayout.LayoutParams(dp(58),dp(33));iconParams.gravity=Gravity.CENTER_HORIZONTAL;item.addView(icon,iconParams);
            TextView label=centeredText(labels[n],11.5f);label.setIncludeFontPadding(false);label.setTextColor(selected?ACCENT:0xFF62768C);if(selected)label.setTypeface(null,Typeface.BOLD);
            label.setPadding(0,dp(3),0,0);label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);item.addView(label,new LinearLayout.LayoutParams(-1,-2));
            items.addView(item,new LinearLayout.LayoutParams(0,dp(64),1));
        }
        panel.addView(items,new LinearLayout.LayoutParams(-1,-2));
        root.addView(panel,new LinearLayout.LayoutParams(-1,-2));
    }
    void activeSignalControls(){
        Intent active=AlarmService.activeIntent(this);renderedSignal=active==null?"":active.getStringExtra("id")+"/"+active.getStringExtra("date");if(active==null)return;
        LinearLayout controls=row();controls.setContentDescription("Активный сигнал");controls.setBackground(background(0xFFE7F0FC));weighted(controls,text("Сигнал активен",12));Button open=plainButton("Открыть",this::openActiveSignal);open.setContentDescription("Открыть активный сигнал");controls.addView(open,new LinearLayout.LayoutParams(-2,dp(44)));Button stop=plainButton("Выключить",this::stopActiveSignal);stop.setContentDescription("Выключить активный сигнал");controls.addView(stop,new LinearLayout.LayoutParams(-2,dp(44)));root.addView(controls);
    }
    void openActiveSignal(){Intent active=AlarmService.activeIntent(this);if(active!=null)startActivity(AlarmService.screenIntent(this,active));else toast("Активного сигнала нет");}
    void stopActiveSignal(){Intent active=AlarmService.activeIntent(this);if(active!=null)Scheduler.stop(this,active.getStringExtra("id"),LocalDate.parse(active.getStringExtra("date")));if(editor==null)render();toast("Сигнал выключен");}
    private void selectedSegment(Button button){
        button.setSelected(true);
        button.setTextColor(ACCENT);
        button.setTypeface(null,Typeface.BOLD);
        button.setBackground(background(Color.WHITE));
        button.setElevation(dp(1));
    }

    void calendar(){
        LinearLayout months=row();months.setBackground(background(Color.WHITE));LinearLayout.LayoutParams monthParams=new LinearLayout.LayoutParams(-1,dp(48));monthParams.setMargins(0,dp(5),0,dp(4));ImageButton previous=calendarArrow(false,"Предыдущий блок месяцев",()->moveMonths(-1));months.addView(previous,new LinearLayout.LayoutParams(dp(48),-1));String monthLabel=scale==12?Integer.toString(first.getYear()):first.format(DateTimeFormatter.ofPattern("LLLL uuuu",new Locale("ru")));monthLabel=monthLabel.substring(0,1).toUpperCase(new Locale("ru"))+monthLabel.substring(1);Button heading=plainButton(monthLabel,this::monthPicker);heading.setTextColor(0xFF172842);heading.setTextSize(18*repo.textScale);heading.setTypeface(null,Typeface.BOLD);heading.setContentDescription("Выбрать месяц и год");months.addView(heading,new LinearLayout.LayoutParams(0,-1,1));ImageButton next=calendarArrow(true,"Следующий блок месяцев",()->moveMonths(1));months.addView(next,new LinearLayout.LayoutParams(dp(48),-1));body.addView(months,monthParams);
        LinearLayout zoom=row();zoom.setPadding(dp(3),dp(3),dp(3),dp(3));zoom.setBackground(background(SURFACE));for(int n:new int[]{1,3,6,12}){Button b=plainButton(n+" мес.",()->{scale=n;if(n==12)first=YearMonth.of(first.getYear(),1);if(first.plusMonths(n-1).getYear()>2100)first=YearMonth.of(2100,12).minusMonths(n-1);render();});b.setPadding(dp(2),0,dp(2),0);b.setSelected(n==scale);b.setTextSize(13*repo.textScale);if(n==scale)selectedSegment(b);zoom.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));}body.addView(zoom);
        Integer missingYear=null;for(int month=0;month<scale;month++){int year=first.plusMonths(month).getYear();if(!repo.official.containsKey(year)){missingYear=year;break;}}if(missingYear!=null){final int loadYear=missingYear;LinearLayout status=row();TextView warning=text(calendarLoading?"Загружаем календарь…":"Праздники на "+loadYear+" не загружены",10);warning.setTextColor(0xFF67778E);weighted(status,warning);Button load=plainButton(calendarLoading?"…":"Загрузить",()->calendarSource(loadYear));load.setTextSize(11);load.setTextColor(0xFF387FD7);load.setEnabled(!calendarLoading);load.setContentDescription("Загрузить производственный календарь");status.addView(load,new LinearLayout.LayoutParams(dp(90),dp(28)));body.addView(status);}
        CalendarGrid grid=new CalendarGrid(this,repo,first,scale,new CalendarGrid.Listener(){public void day(LocalDate d){showDay(d);}public void month(YearMonth m){first=m;scale=1;render();}public void swipe(int direction){moveMonths(direction);}});LinearLayout.LayoutParams gridParams=scale==1?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(-1,0,1);gridParams.setMargins(0,dp(7),0,dp(5));grid.setTag("calendar-grid");if(scale==3){ScrollView monthScroll=new ScrollView(this);monthScroll.setTag("calendar-three-month-scroll");monthScroll.setFillViewport(false);monthScroll.setClipToPadding(false);monthScroll.addView(grid,new ScrollView.LayoutParams(-1,-2));LinearLayout.LayoutParams scrollParams=new LinearLayout.LayoutParams(-1,0,1);scrollParams.setMargins(0,dp(7),0,dp(5));body.addView(monthScroll,scrollParams);}else body.addView(grid,gridParams);
        LinearLayout legend=column();legend.setContentDescription("Легенда типов дней");String[] labels={"Праздник","Выходной","Сокращённый","Напоминание"};int[] colors={DayStyle.RED,DayStyle.GRAY,DayStyle.YELLOW,DayStyle.BLUE};
        for(int line=0;line<2;line++){LinearLayout legendRow=row();for(int column=0;column<2;column++){int n=line*2+column;LinearLayout item=row();item.setPadding(dp(5),dp(1),dp(5),dp(1));View swatch=new View(this);android.graphics.drawable.GradientDrawable chip=background(colors[n]);chip.setCornerRadius(dp(4));chip.setStroke(dp(1),CalendarGrid.darker(colors[n]));swatch.setBackground(chip);item.addView(swatch,new LinearLayout.LayoutParams(dp(11),dp(11)));TextView label=text(labels[n],12.5f);label.setPadding(dp(6),dp(1),0,dp(1));label.setTextColor(0xFF40516A);label.setSingleLine(true);item.addView(label,new LinearLayout.LayoutParams(-2,-2));legendRow.addView(item,new LinearLayout.LayoutParams(0,-2,1));}legend.addView(legendRow);}body.addView(legend);
        if(scale==1)monthReminders();
    }
    void monthReminders(){
        LinearLayout panel=column();panel.setBackground(outline(Color.WHITE,16));panel.setPadding(dp(6),dp(4),dp(6),0);panel.setContentDescription("Напоминания выбранного месяца");
        TextView heading=text("Напоминания текущего месяца",14);heading.setTypeface(null,Typeface.BOLD);heading.setPadding(dp(10),dp(6),dp(10),dp(6));panel.addView(heading);
        ScrollView scroll=new ScrollView(this);scroll.setContentDescription("Список напоминаний месяца");monthReminderList=column();scroll.addView(monthReminderList);panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,0,1);params.setMargins(0,dp(6),0,dp(4));body.addView(panel,params);monthReminderLimit=300;renderMonthReminders();
    }
    void renderMonthReminders(){
        monthReminderList.removeAllViews();List<Repository.Occurrence> entries=repo.occurrences(first.atDay(1),first.atEndOfMonth());
        entries.sort(Comparator.comparing(Repository.Occurrence::done).thenComparing(o->o.date).thenComparing(o->o.event.time).thenComparing(o->o.event.title));
        if(entries.isEmpty()){TextView empty=text("В этом месяце напоминаний нет",13);empty.setTextColor(0xFF718096);empty.setPadding(dp(10),dp(12),dp(10),dp(12));monthReminderList.addView(empty);return;}
        for(int n=0;n<Math.min(entries.size(),monthReminderLimit);n++){
            Repository.Occurrence o=entries.get(n);TextView item=text(o.date.format(DateTimeFormatter.ofPattern("d MMMM",new Locale("ru")))+" — "+o.event.title,14);
            item.setTag(o);item.setMinHeight(dp(36));item.setGravity(Gravity.CENTER_VERTICAL);item.setIncludeFontPadding(false);item.setPadding(dp(10),dp(4),dp(10),dp(4));styleMonthRow(item,o);item.setOnClickListener(v->showEvent(o));monthReminderList.addView(item,new LinearLayout.LayoutParams(-1,-2));
            if(n+1<entries.size()){View divider=new View(this);divider.setBackgroundColor(0xFFEDF2F7);monthReminderList.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));}
        }
        if(entries.size()>monthReminderLimit)monthReminderList.addView(button("Показать ещё",()->{monthReminderLimit+=300;renderMonthReminders();}));
    }
    void styleMonthRow(TextView item,Repository.Occurrence o){
        boolean overdue=!o.done()&&o.date.atTime(o.event.time).isBefore(LocalDateTime.now());
        item.setTextColor(o.done()?0xFF8C96A5:overdue?0xFFBF3F4B:0xFF304350);
        item.setPaintFlags(o.done()?item.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG:item.getPaintFlags()&~Paint.STRIKE_THRU_TEXT_FLAG);
    }
    void refreshMonthRowStyles(){for(int n=0;n<monthReminderList.getChildCount();n++){View child=monthReminderList.getChildAt(n);if(child instanceof TextView&&child.getTag() instanceof Repository.Occurrence)styleMonthRow((TextView)child,(Repository.Occurrence)child.getTag());}}
    void moveMonths(int direction){YearMonth next=first.plusMonths((long)direction*scale);if(next.getYear()<2026||next.plusMonths(scale-1).getYear()>2100){toast("Диапазон календаря: 2026–2100");return;}first=next;render();}
    void monthPicker(){
        LinearLayout panel=column();panel.setPadding(dp(20),dp(6),dp(20),dp(4));
        TextView instruction=text("Укажите месяц и год",15);instruction.setTypeface(null,Typeface.BOLD);instruction.setPadding(0,0,0,dp(8));panel.addView(instruction);
        LinearLayout fields=row();
        LinearLayout monthColumn=column();TextView monthLabel=text("Месяц",13);monthLabel.setTextColor(0xFF536B8B);monthColumn.addView(monthLabel);
        EditText monthInput=new EditText(this);monthInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);monthInput.setSingleLine(true);monthInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2)});monthInput.setText(String.format(Locale.ROOT,"%02d",first.getMonthValue()));monthInput.setSelectAllOnFocus(true);monthInput.setHint("01–12");monthInput.setContentDescription("Номер месяца");monthInput.setTextSize(17*repo.textScale);monthInput.setTextColor(0xFF172540);monthInput.setPadding(dp(12),0,dp(12),0);monthInput.setBackground(outline(Color.WHITE,12));monthInput.setMinHeight(dp(52));monthColumn.addView(monthInput,new LinearLayout.LayoutParams(-1,dp(52)));fields.addView(monthColumn,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout yearColumn=column();TextView yearLabel=text("Год",13);yearLabel.setTextColor(0xFF536B8B);yearColumn.addView(yearLabel);
        EditText yearInput=new EditText(this);yearInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);yearInput.setSingleLine(true);yearInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4)});yearInput.setText(Integer.toString(first.getYear()));yearInput.setSelectAllOnFocus(true);yearInput.setHint("2026–2100");yearInput.setContentDescription("Год календаря");yearInput.setTextSize(17*repo.textScale);yearInput.setTextColor(0xFF172540);yearInput.setPadding(dp(12),0,dp(12),0);yearInput.setBackground(outline(Color.WHITE,12));yearInput.setMinHeight(dp(52));yearColumn.addView(yearInput,new LinearLayout.LayoutParams(-1,dp(52)));LinearLayout.LayoutParams yearParams=new LinearLayout.LayoutParams(0,-2,1.5f);yearParams.leftMargin=dp(12);fields.addView(yearColumn,yearParams);panel.addView(fields);
        TextView help=text("Месяц: 01–12  •  Год: 2026–2100",12);help.setTextColor(0xFF67778E);help.setPadding(0,dp(10),0,0);panel.addView(help);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Месяц и год").setView(panel).setPositiveButton("Открыть",null).setNegativeButton("Отмена",null).create();
        dialog.setOnShowListener(v->dialog.getButton(-1).setOnClickListener(b->{
            int month,year;
            try{month=Integer.parseInt(monthInput.getText().toString().trim());}catch(NumberFormatException e){monthInput.setError("Введите месяц от 01 до 12");return;}
            if(month<1||month>12){monthInput.setError("Введите месяц от 01 до 12");return;}
            try{year=Integer.parseInt(yearInput.getText().toString().trim());}catch(NumberFormatException e){yearInput.setError("Введите год от 2026 до 2100");return;}
            if(year<2026||year>2100){yearInput.setError("Введите год от 2026 до 2100");return;}
            YearMonth selected=YearMonth.of(year,month);first=scale==12?YearMonth.of(year,1):selected;if(first.plusMonths(scale-1).getYear()>2100)scale=1;
            dialog.dismiss();render();
        }));dialog.show();
    }
    void showDay(LocalDate d){
        if(dayDialog!=null)dayDialog.dismiss();
        Dialog dialog=new Dialog(this);dayDialog=dialog;
        LinearLayout sheet=column();sheet.setPadding(dp(20),dp(12),dp(20),dp(20));sheet.setBackground(background(SURFACE));
        LinearLayout top=row();top.setPadding(0,0,0,dp(12));TextView date=text(d.format(DATE),22);date.setTypeface(null,Typeface.BOLD);date.setPadding(0,0,dp(8),0);weighted(top,date);
        ImageButton close=dayIcon(R.drawable.ic_close,"Закрыть окно дня",false,dialog::dismiss);close.setPadding(dp(15),dp(15),dp(15),dp(15));close.setBackground(new android.graphics.drawable.InsetDrawable(outline(Color.WHITE,10),dp(8)));top.addView(close,new LinearLayout.LayoutParams(dp(48),dp(48)));sheet.addView(top);
        LinearLayout content=column();ScrollView scroll=new ScrollView(this){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                int limit=Math.max(dp(80),(int)(getResources().getDisplayMetrics().heightPixels*.85)-top.getMeasuredHeight()-dp(32));
                super.onMeasure(widthSpec,View.MeasureSpec.makeMeasureSpec(Math.min(limit,View.MeasureSpec.getSize(heightSpec)),View.MeasureSpec.AT_MOST));
            }
        };scroll.setClipToPadding(false);scroll.addView(content);sheet.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
        int type=repo.dayType(d);Integer official=repo.officialType(d);boolean locked=official!=null&&official==DayStyle.HOLIDAY;
        LinearLayout properties=column();properties.setPadding(dp(12),dp(12),dp(12),dp(12));properties.setBackground(outline(Color.WHITE,18));
        TextView caption=text("Свойства дня",12);caption.setPadding(0,0,0,dp(6));caption.setTextColor(0xFF67778E);properties.addView(caption);
        TextView name=text(repo.dayName(d),17);name.setTypeface(null,Typeface.BOLD);name.setPadding(dp(10),dp(8),dp(10),dp(8));name.setBackground(background(type==DayStyle.HOLIDAY?DayStyle.RED:type==DayStyle.SHORT?DayStyle.YELLOW:type==DayStyle.WEEKEND?DayStyle.GRAY:0xFFF0F4FA));properties.addView(name);
        Repository.Mark personal=repo.marks.get(d);if(personal!=null&&locked){TextView note=text("Личная пометка: "+(personal.type==DayStyle.HOLIDAY?personal.name:"Сокращённый день"),12);note.setTextColor(0xFF67778E);properties.addView(note);}
        LinearLayout types=row();types.setPadding(0,dp(10),0,0);
        String[] labels={"Обычный","Праздник","Сокращённый"};int[] values={DayStyle.WORK,DayStyle.HOLIDAY,DayStyle.SHORT};
        Runnable[] actions={()->{repo.marks.remove(d);repo.usePersonalMark(d);persist();refreshDay(d);},()->holiday(d),()->{repo.marks.put(d,new Repository.Mark(DayStyle.SHORT,""));repo.usePersonalMark(d);persist();refreshDay(d);}};
        for(int n=0;n<labels.length;n++){
            Button choice=button(labels[n],actions[n]);boolean selected=type==values[n]||n==0&&type==DayStyle.WEEKEND;choice.setSelected(selected);choice.setEnabled(!locked);choice.setTextSize(12*repo.textScale);choice.setPadding(dp(3),dp(10),dp(3),dp(10));choice.setMinimumHeight(dp(48));choice.setTypeface(null,selected?Typeface.BOLD:Typeface.NORMAL);choice.setTextColor(locked?0xFF7C8798:selected?ACCENT:0xFF536B8B);choice.setBackground(outline(selected?locked?0xFFE6EAF0:DayStyle.BLUE:SURFACE,12));
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);if(n>0)params.leftMargin=dp(6);types.addView(choice,params);
        }
        properties.addView(types);boolean customColor=type==DayStyle.WORK;Button color=button("Цвет дня",()->palette(d));color.setEnabled(customColor);color.setContentDescription("Выбрать цвет дня");GradientDrawable swatch=new GradientDrawable();swatch.setShape(GradientDrawable.OVAL);swatch.setColor(DayStyle.color(type,1,repo.colors.get(d)));swatch.setStroke(dp(1),0xFFB5C6DC);swatch.setBounds(0,0,dp(20),dp(20));color.setCompoundDrawablesRelative(swatch,null,null,null);color.setCompoundDrawablePadding(dp(8));LinearLayout.LayoutParams colorParams=new LinearLayout.LayoutParams(-1,-2);colorParams.topMargin=dp(10);properties.addView(color,colorParams);
        if(!customColor||repo.activeCount(d)==0){String explanation=customColor?"Цвет появится на календаре, когда есть активные напоминания":type==DayStyle.HOLIDAY?"У праздника цвет фиксированный":type==DayStyle.SHORT?"У сокращённого дня цвет фиксированный":"У выходного дня цвет фиксированный";TextView note=text(explanation,12);note.setTextColor(0xFF67778E);properties.addView(note);}content.addView(properties);
        LinearLayout heading=row();heading.setPadding(0,dp(16),0,dp(10));TextView title=text("Напоминания",19);title.setTypeface(null,Typeface.BOLD);title.setPadding(0,0,0,0);heading.addView(title,new LinearLayout.LayoutParams(-2,-2));
        ImageButton add=dayIcon(R.drawable.ic_add,"Добавить напоминание на выбранную дату",true,()->{dialog.dismiss();openEditor(null,d,false);});add.setPadding(dp(14),dp(14),dp(14),dp(14));add.setBackground(new android.graphics.drawable.InsetDrawable(outline(ACCENT,10),dp(6)));LinearLayout.LayoutParams addParams=new LinearLayout.LayoutParams(dp(48),dp(48));addParams.leftMargin=dp(12);heading.addView(add,addParams);content.addView(heading);
        List<Repository.Occurrence> list=repo.occurrences(d,d);list.sort(Comparator.comparing(Repository.Occurrence::done).thenComparing(o->o.event.time));
        if(list.isEmpty()){LinearLayout empty=column();empty.setPadding(dp(14),dp(12),dp(14),dp(14));empty.setBackground(outline(Color.WHITE,18));TextView message=text("Нет напоминаний",16);message.setTextColor(0xFF67778E);message.setPadding(0,0,0,dp(12));empty.addView(message);Button create=primaryButton("+ Добавить напоминание",()->{dialog.dismiss();openEditor(null,d,false);});create.setMinimumHeight(dp(48));empty.addView(create,new LinearLayout.LayoutParams(-1,-2));content.addView(empty);}else for(Repository.Occurrence o:list)content.addView(eventRow(o,false));
        final float[] down={0};scroll.setOnTouchListener((v,e)->{if(e.getAction()==MotionEvent.ACTION_DOWN)down[0]=e.getY();if(e.getAction()==MotionEvent.ACTION_UP&&e.getY()-down[0]>dp(80)&&scroll.getScrollY()==0){dialog.dismiss();return true;}return false;});dialog.setCanceledOnTouchOutside(true);dialog.setContentView(sheet);Window w=dialog.getWindow();w.setBackgroundDrawableResource(android.R.color.transparent);w.setGravity(Gravity.BOTTOM);dialog.show();w.setLayout(-1,-2);
    }
    ImageButton dayIcon(int icon,String label,boolean primary,Runnable action){
        ImageButton button=new ImageButton(this);button.setImageResource(icon);button.setContentDescription(label);button.setPadding(dp(12),dp(12),dp(12),dp(12));button.setBackground(outline(primary?ACCENT:Color.WHITE,14));button.setImageTintList(android.content.res.ColorStateList.valueOf(primary?Color.WHITE:0xFF536B8B));button.setOnClickListener(v->action.run());return button;
    }
    void refreshDay(LocalDate d){if(dayDialog!=null)dayDialog.dismiss();render();showDay(d);}
    void holiday(LocalDate d){EditText name=new EditText(this);name.setHint("Название праздника");Repository.Mark mark=repo.marks.get(d);if(mark!=null)name.setText(mark.name);AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Собственный праздник").setView(name).setPositiveButton("Сохранить",null).setNegativeButton("Отмена",null).create();dialog.setOnShowListener(v->dialog.getButton(-1).setOnClickListener(b->{if(name.getText().toString().trim().isEmpty()){name.setError("Введите название");return;}repo.marks.put(d,new Repository.Mark(DayStyle.HOLIDAY,name.getText().toString().trim()));repo.usePersonalMark(d);persist();dialog.dismiss();refreshDay(d);}));dialog.show();}
    void palette(LocalDate d){
        if(repo.dayType(d)!=DayStyle.WORK)return;
        int[] colors={DayStyle.BLUE,0xFFE7E0F6,0xFFDEEFE3,0xFFFFE8D9,0xFFF5DFED};String[] names={"Голубой","Лавандовый","Мятный","Персиковый","Розовый"};int selected=repo.colors.getOrDefault(d,DayStyle.BLUE);
        LinearLayout panel=column();panel.setPadding(dp(18),dp(8),dp(18),dp(12));TextView hint=text("Выберите оттенок",14);hint.setTextColor(0xFF67778E);panel.addView(hint);LinearLayout swatches=row();panel.addView(swatches);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Цвет дня").setView(panel).setNegativeButton("Отмена",null).create();
        for(int n=0;n<colors.length;n++){
            final int color=colors[n];boolean checked=color==selected;FrameLayout cell=new FrameLayout(this);swatches.addView(cell,new LinearLayout.LayoutParams(0,dp(64),1));
            Button choice=button(checked?"✓":"",()->{repo.colors.put(d,color);persist();dialog.dismiss();refreshDay(d);});choice.setContentDescription(names[n]);choice.setTooltipText(names[n]);choice.setSelected(checked);choice.setTextSize(18*repo.textScale);choice.setIncludeFontPadding(false);choice.setPadding(0,0,0,0);choice.setTextColor(0xFF245B9C);
            GradientDrawable circle=new GradientDrawable();circle.setShape(GradientDrawable.OVAL);circle.setColor(color);circle.setStroke(dp(checked?2:1),checked?ACCENT:0xFFB5C6DC);choice.setBackground(new android.graphics.drawable.InsetDrawable(circle,dp(6)));cell.addView(choice,new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.CENTER));
        }
        dialog.show();
    }
    View eventRow(Repository.Occurrence o,boolean selectable){
        boolean series=selectable&&section==2;LinearLayout line=column();line.setPadding(dp(10),dp(7),dp(10),dp(7));line.setBackground(outline(selection.contains(o.event.id)?0xFFDFEFFB:Color.WHITE,14));LinearLayout.LayoutParams eventParams=new LinearLayout.LayoutParams(-1,-2);eventParams.setMargins(0,dp(4),0,dp(4));line.setLayoutParams(eventParams);TextView t=text(o.event.time.format(TIME)+"  "+o.event.title+(o.event.repeat!=Event.Repeat.NONE||!o.event.familyId.equals(o.event.id)?" 🔁":""),16);if(!series&&o.done()){t.setPaintFlags(t.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG);t.setTextColor(0xFF717A84);}else if(!series&&o.date.atTime(o.event.time).isBefore(LocalDateTime.now())){t.setTextColor(0xFF925368);line.addView(text(Recurrence.active(o.event,o.date,LocalDate.now())?"Просрочено":"Не выполнено",11));}android.text.SpannableString eventLabel=new android.text.SpannableString(t.getText());eventLabel.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),0,5,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);t.setText(eventLabel);LinearLayout eventLine=row();weighted(eventLine,t);TextView arrow=text("›",20);arrow.setTextColor(0xFF6B87AA);eventLine.addView(arrow);line.addView(eventLine);line.setOnClickListener(v->{if(selectable&&!selection.isEmpty()){if(!selection.add(o.event.id))selection.remove(o.event.id);render();}else if(series){Repository.Occurrence actual=seriesOccurrence(o.event);if(actual!=null)showEvent(actual);else showSeriesSummary(o.event);}else showEvent(o);});if(selectable)line.setOnLongClickListener(v->{selection.add(o.event.id);render();return true;});return line;
    }
    void showEvent(Repository.Occurrence o){
        LinearLayout content=column();content.setPadding(dp(16),dp(8),dp(16),dp(8));content.addView(text(o.date.format(DATE)+" · "+o.event.time.format(TIME),17));if(!o.event.description.trim().isEmpty())content.addView(text(o.event.description,16));content.addView(text(REPEATS[o.event.repeat.ordinal()]+" · "+(o.event.alarm?"Сигнал":"PUSH"),14));content.addView(text("Предварительно: "+(o.event.earlyMinutes.isEmpty()?"нет":o.event.earlyMinutes+" мин."),13));AlertDialog dialog=new AlertDialog.Builder(this).setTitle(o.event.title).setNegativeButton("Закрыть",null).create();content.addView(button("Изменить",()->{dialog.dismiss();if(dayDialog!=null)dayDialog.dismiss();if(o.event.repeat==Event.Repeat.NONE&&!hasRecurringFamily(o.event))openEditor(o.event,o.date,false);else new AlertDialog.Builder(this).setTitle("Изменить повторение").setItems(new String[]{"Только это событие","Всю серию (будущие даты)"},(d,n)->openEditor(n==0?o.event:familyTemplate(o.event),o.date,n==0)).show();}));content.addView(button(o.done()?"Снять отметку выполнения":"Выполнено",()->{boolean markDone=!o.done();repo.complete(o,markDone);if(markDone)Scheduler.stop(this,o.event.id,o.date);else{getSharedPreferences("alarm-stop",0).edit().remove(Scheduler.key(o.event.id,o.date)).apply();schedule();}dialog.dismiss();render();if(dayDialog!=null&&dayDialog.isShowing())refreshDay(o.date);toast("Отметка сохранена");}));content.addView(button("Удалить",()->{dialog.dismiss();confirmDelete(Collections.singleton(o.event.id));}));ScrollView scroll=new ScrollView(this);scroll.addView(content);dialog.setView(scroll);dialog.show();
    }
    Repository.Occurrence seriesOccurrence(Event event){LocalDate from=LocalDate.of(allYears?2026:managerYear,1,1),to=LocalDate.of(allYears?2100:managerYear,12,31),today=LocalDate.now();try{LocalDate searched=LocalDate.parse(query.trim(),DATE);if(!searched.isBefore(from)&&!searched.isAfter(to)&&Recurrence.occurs(event,searched)&&Recurrence.retained(event,searched,today))return new Repository.Occurrence(event,searched);}catch(DateTimeParseException ignored){}LocalDate last=null;for(LocalDate date:Recurrence.dates(event,from,to)){if(!Recurrence.retained(event,date,today))continue;last=date;if(date.atTime(event.time).isAfter(LocalDateTime.now()))return new Repository.Occurrence(event,date);}return last==null?null:new Repository.Occurrence(event,last);}
    void showSeriesSummary(Event event){LinearLayout content=column();content.setPadding(dp(16),dp(8),dp(16),dp(8));content.addView(text("Начало серии: "+event.start.format(DATE),16));content.addView(text(REPEATS[event.repeat.ordinal()]+" · "+event.time.format(TIME),16));content.addView(text("Нет сохранённых срабатываний за выбранный год",13));if(!event.description.trim().isEmpty())content.addView(text(event.description,16));AlertDialog dialog=new AlertDialog.Builder(this).setTitle(event.title).setView(content).setNegativeButton("Закрыть",null).create();content.addView(button("Изменить будущие срабатывания",()->{dialog.dismiss();Event template=familyTemplate(event);openEditor(template,template.start,false);}));content.addView(button("Удалить серию",()->{dialog.dismiss();confirmDelete(Collections.singleton(event.id));}));dialog.show();}
    boolean hasRecurringFamily(Event event){for(Event e:repo.events)if(e.familyId.equals(event.familyId)&&e.repeat!=Event.Repeat.NONE)return true;return false;}
    Event familyTemplate(Event event){Event fallback=null,future=null;LocalDate best=null;LocalDateTime now=LocalDateTime.now();for(Event e:repo.events){if(!e.familyId.equals(event.familyId)||e.repeat==Event.Repeat.NONE)continue;LocalDate effective=e.notBefore==null?e.start:e.notBefore;if(fallback==null||effective.isAfter(fallback.notBefore==null?fallback.start:fallback.notBefore))fallback=e;LocalDate boundary=Recurrence.futureBoundary(e,now);if(boundary.getYear()>2100||e.until!=null&&e.until.isBefore(boundary))continue;LocalDate end=boundary.getYear()==2100?LocalDate.of(2100,12,31):boundary.plusYears(1);if(!Recurrence.dates(e,boundary,end).isEmpty()&&(best==null||boundary.isBefore(best))){future=e;best=boundary;}}return future!=null?future:fallback!=null?fallback:event;}
    void confirmDelete(Set<String> ids){Set<String> copy=new HashSet<>(ids);new AlertDialog.Builder(this).setTitle("Удалить: "+copy.size()+"?").setMessage("Повторяющиеся записи удаляются вместе со всей серией и её историей.").setPositiveButton("Удалить",(d,n)->{repo.deleteFamilies(copy);selection.clear();schedule();render();if(dayDialog!=null)dayDialog.dismiss();}).setNegativeButton("Отмена",null).show();}
    // The reminders manager uses its own rows; dialog and calendar rows stay unchanged.
    View managerEventRow(Repository.Occurrence o){
        boolean series=section==2,selected=selection.contains(o.event.id);
        LinearLayout card=column();card.setPadding(dp(12),dp(7),dp(10),dp(7));card.setBackground(outline(selected?0xFFDFEFFB:Color.WHITE,15));
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.setMargins(0,dp(4),0,dp(4));card.setLayoutParams(cp);
        card.setContentDescription("Напоминание: "+o.event.title+(series?", серия":", "+o.date.format(DATE)));
        LinearLayout main=row();
        TextView time=centeredText(series?"Серия":o.event.time.format(TIME),13);time.setTypeface(null,Typeface.BOLD);
        time.setTextColor(0xFF245B9C);time.setBackground(background(0xFFEDF3FC));time.setPadding(dp(4),dp(9),dp(4),dp(9));
        main.addView(time,new LinearLayout.LayoutParams(dp(66),-2));
        TextView title=text(o.event.title,15.5f);title.setTypeface(null,Typeface.BOLD);title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setPadding(dp(10),dp(4),dp(4),dp(4));
        if(!series&&o.done()){title.setPaintFlags(title.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG);title.setTextColor(0xFF798596);}
        weighted(main,title);
        // The recurrence indicator belongs to the title row, not a second card row.
        // An icon with a spoken/long-press label avoids truncating titles at large text sizes.
        if(!series&&(o.event.repeat!=Event.Repeat.NONE||!o.event.familyId.equals(o.event.id))){
            TextView recurring=centeredText("↻",18);
            recurring.setContentDescription("Повторяется");recurring.setTooltipText("Повторяется");
            recurring.setIncludeFontPadding(false);recurring.setTextColor(0xFF245B9C);
            recurring.setBackground(background(0xFFEDF3FC));recurring.setPadding(0,0,0,0);
            main.addView(recurring,new LinearLayout.LayoutParams(dp(32),dp(32)));
        }
        TextView arrow=centeredText("›",22);arrow.setTextColor(0xFF8297AF);
        main.addView(arrow,new LinearLayout.LayoutParams(dp(24),-2));card.addView(main);
        String status="";
        if(series)status=REPEATS[o.event.repeat.ordinal()];
        else if(o.done())status="✓ Выполнено";
        else if(o.date.atTime(o.event.time).isBefore(LocalDateTime.now()))status=Recurrence.active(o.event,o.date,LocalDate.now())?"Просрочено":"Не выполнено";
        // Keep important completion/overdue labels, but never add a lower row just for recurrence.
        if(!status.isEmpty()){
            TextView info=text(status,12);
            info.setPadding(dp(76),0,dp(20),dp(2));info.setTextColor(!series&&!o.done()?0xFFB35463:0xFF6B7F98);
            card.addView(info);
        }
        card.setOnClickListener(v->{
            if(!selection.isEmpty()){if(!selection.add(o.event.id))selection.remove(o.event.id);render();}
            else if(series){Repository.Occurrence actual=seriesOccurrence(o.event);if(actual!=null)showEvent(actual);else showSeriesSummary(o.event);}
            else showEvent(o);
        });
        card.setOnLongClickListener(v->{selection.add(o.event.id);render();return true;});
        return card;
    }
    void manager(){
        EditText search=new EditText(this);search.setSingleLine(true);search.setHint("Название, описание или дата");
        android.graphics.drawable.Drawable searchIcon=getDrawable(R.drawable.ic_search);searchIcon.setBounds(0,0,dp(20),dp(20));
        search.setCompoundDrawablesRelative(searchIcon,null,null,null);search.setCompoundDrawablePadding(dp(10));
        search.setText(query);search.setTextSize(15*repo.textScale);search.setTextColor(0xFF40516A);
        search.setPadding(dp(14),dp(12),dp(12),dp(12));search.setMinimumHeight(dp(52));search.setBackground(outline(Color.WHITE,16));
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.setMargins(0,dp(8),0,dp(8));body.addView(search,sp);
        LinearLayout period=column();period.setPadding(dp(6),0,dp(6),0);period.setBackground(outline(Color.WHITE,16));
        // One compact 48dp row: year navigation and the all-years checkbox share the card.
        LinearLayout years=row();
        ImageButton previous=calendarArrow(false,"Предыдущий год напоминаний",()->{if(managerYear>2026){managerYear--;listLimit=300;render();}});
        years.addView(previous,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView year=centeredText(allYears?"Все годы":Integer.toString(managerYear),17);year.setTypeface(null,Typeface.BOLD);
        year.setContentDescription("Выбранный период напоминаний");years.addView(year,new LinearLayout.LayoutParams(dp(92),dp(48)));
        ImageButton next=calendarArrow(true,"Следующий год напоминаний",()->{if(managerYear<2100){managerYear++;listLimit=300;render();}});
        years.addView(next,new LinearLayout.LayoutParams(dp(48),dp(48)));
        previous.setEnabled(!allYears&&managerYear>2026);next.setEnabled(!allYears&&managerYear<2100);
        previous.setAlpha(previous.isEnabled()?1f:.35f);next.setAlpha(next.isEnabled()?1f:.35f);
        CheckBox all=new CheckBox(this);all.setText("Искать во всех годах");
        all.setTextSize(13*repo.textScale);all.setTextColor(0xFF40516A);all.setChecked(allYears);
        all.setIncludeFontPadding(false);all.setMinWidth(0);all.setMinimumHeight(dp(48));
        all.setMaxLines(3);all.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        years.addView(all,new LinearLayout.LayoutParams(0,-2,1));period.addView(years);body.addView(period);
        TextView filtersTitle=text("Показывать",12);filtersTitle.setTextColor(0xFF6B7F98);
        filtersTitle.setPadding(dp(6),dp(9),dp(6),dp(2));body.addView(filtersTitle);
        // Two readable rows keep every manager filter visible at large text sizes.
        LinearLayout sections=column();sections.setBackground(background(SURFACE));sections.setPadding(dp(2),dp(2),dp(2),dp(2));
        String[] labels={"Предстоящие","Прошедшие","Повторяющиеся","Все"};
        for(int rowIndex=0;rowIndex<2;rowIndex++){
            LinearLayout filterRow=row();
            for(int col=0;col<2;col++){
                final int index=rowIndex*2+col;
                Button option=plainButton(labels[index],()->{section=index;listLimit=300;render();});
                option.setTextSize(13f*repo.textScale);option.setPadding(dp(6),0,dp(6),0);option.setMaxLines(1);
                if(index==section)selectedSegment(option);
                LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,dp(48),1);cell.setMargins(dp(2),dp(2),dp(2),dp(2));filterRow.addView(option,cell);
            }
            sections.addView(filterRow,new LinearLayout.LayoutParams(-1,-2));
        }
        LinearLayout.LayoutParams sectionParams=new LinearLayout.LayoutParams(-1,-2);sectionParams.setMargins(0,dp(7),0,dp(4));body.addView(sections,sectionParams);
        if(!selection.isEmpty()){LinearLayout selected=row();weighted(selected,text("Выбрано: "+selection.size(),16));selected.addView(button("Удалить",()->confirmDelete(selection)));selected.addView(button("Отмена",()->{selection.clear();render();}));body.addView(selected);}
        FrameLayout content=new FrameLayout(this);ScrollView scroll=new ScrollView(this);scroll.setClipToPadding(false);scroll.setPadding(0,0,0,dp(72));LinearLayout list=column();scroll.addView(list);content.addView(scroll,new FrameLayout.LayoutParams(-1,-1));Button add=primaryButton("+",()->openEditor(null,LocalDate.now(),false));add.setContentDescription("Добавить напоминание");add.setTextSize(26);add.setPadding(0,0,0,0);GradientDrawable circle=background(ACCENT);circle.setCornerRadius(dp(18));add.setBackground(circle);FrameLayout.LayoutParams addParams=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.RIGHT|Gravity.BOTTOM);addParams.setMargins(0,0,dp(2),dp(10));content.addView(add,addParams);body.addView(content,new LinearLayout.LayoutParams(-1,0,1));renderList(list);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){query=s.toString();listLimit=300;renderList(list);}public void afterTextChanged(Editable e){}});all.setOnCheckedChangeListener((v,checked)->{allYears=checked;listLimit=300;year.setText(checked?"Все годы":Integer.toString(managerYear));previous.setEnabled(!checked&&managerYear>2026);next.setEnabled(!checked&&managerYear<2100);previous.setAlpha(previous.isEnabled()?1f:.35f);next.setAlpha(next.isEnabled()?1f:.35f);renderList(list);});
    }
    void renderList(LinearLayout list){
        list.removeAllViews();String q=query.trim().toLowerCase(new Locale("ru"));List<Repository.Occurrence> entries=new ArrayList<>();
        if(section==2){Set<String> families=new HashSet<>();List<Event> sorted=new ArrayList<>(repo.events);sorted.sort(Comparator.comparing((Event e)->e.notBefore==null?e.start:e.notBefore).reversed());for(Event e:sorted)if(e.repeat!=Event.Repeat.NONE&&!families.contains(e.familyId)&&(allYears||!Recurrence.dates(e,LocalDate.of(managerYear,1,1),LocalDate.of(managerYear,12,31)).isEmpty())){Repository.Occurrence actual=seriesOccurrence(e);entries.add(actual==null?new Repository.Occurrence(e,e.start):actual);families.add(e.familyId);}}
        int total = 0;
        if (section != 2) {
            ReminderPage page = ReminderPage.search(repo.events, LocalDate.of(allYears ? 2026 : managerYear, 1, 1),
                    LocalDate.of(allYears ? 2100 : managerYear, 12, 31), LocalDate.now(), section, q, DATE, listLimit);
            total = page.total();
            for (ReminderPage.Row row : page.orderedRows()) entries.add(new Repository.Occurrence(row.event, row.date));
        }
        int shown=0;String group="";LinearLayout rows=column();
        for(Repository.Occurrence o:entries){
            if (section == 2) {
                if (!q.isEmpty() && !(o.event.title+" "+o.event.description+" "+o.date.format(DATE)).toLowerCase(new Locale("ru")).contains(q)) continue;
                total++;
                if (shown >= listLimit) continue;
            }
            shown++;
            String g=section==2?"Серии":o.date.format(DATE);
            if(!g.equals(group)){group=g;TextView date=text(g,13);date.setTypeface(null,Typeface.BOLD);date.setTextColor(0xFF405C7C);date.setPadding(dp(12),dp(9),dp(10),dp(5));rows.addView(date);}
            rows.addView(managerEventRow(o));
        }
        String[] types={"Предстоящие","Прошедшие","Повторяющиеся","Все"};
        TextView summary=text(types[section]+" · "+(allYears?"все годы":managerYear)+" · найдено: "+total,12);
        summary.setTextColor(0xFF63768E);summary.setPadding(dp(6),dp(10),dp(6),dp(6));list.addView(summary);
        if(total==0){
            LinearLayout empty=column();empty.setGravity(Gravity.CENTER);empty.setPadding(dp(14),dp(24),dp(14),dp(24));empty.setBackground(outline(Color.WHITE,16));
            TextView heading=centeredText(q.isEmpty()?"Здесь пока нет напоминаний":"Ничего не найдено",16);heading.setTypeface(null,Typeface.BOLD);empty.addView(heading);
            TextView hint=centeredText(q.isEmpty()?"Создайте запись кнопкой + или выберите другой раздел.":"Измените запрос, год или раздел.",13);
            hint.setTextColor(0xFF6B7F98);empty.addView(hint);list.addView(empty);
        }else list.addView(rows);
        if(total>shown)list.addView(button("Показать ещё ("+(total-shown)+")",()->{listLimit+=300;renderList(list);}));
    }
    void settings(){
        ScrollView scroll=new ScrollView(this);LinearLayout list=column();scroll.addView(list);body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        settingsGroup(list,"Календарь и внешний вид");
        settingsRow(list,R.drawable.ic_pref_production,0xFFC14259,"Производственный календарь","Загрузка праздников и рабочих дней",0xFFF9E6E8,this::productionSettings);
        settingsRow(list,R.drawable.ic_pref_type,0xFF316AC2,"Размер текста",textSizeName(),0xFFE7F0FC,()->{String[] labels={"Маленький","Средний","Крупный"};float[] values={.85f,1f,1.15f};int selected=repo.textScale==.85f?0:repo.textScale==1.15f?2:1;new AlertDialog.Builder(this).setTitle("Размер текста").setSingleChoiceItems(labels,selected,(d,n)->{repo.textScale=values[n];persist();d.dismiss();render();}).setNegativeButton("Закрыть",null).show();});
        settingsGroup(list,"Уведомления и сигналы");
        settingsRow(list,R.drawable.ic_pref_sound,0xFF216BD4,"Звук и вибрация","Сигнал: "+signalSoundName()+" · "+repo.signalVolume+"%\nВибрация: "+VIBRATION_NAMES[repo.vibrationPattern],0xFFE7F0FC,this::soundSettings);
        settingsRow(list,R.drawable.ic_pref_access,0xFF316AC2,"Разрешения Android / Xiaomi","Уведомления, точное время и фоновая работа",0xFFE7F0FC,this::permissionSettings);
        settingsRow(list,R.drawable.ic_pref_push,0xFFA76711,"Проверка PUSH-уведомлений","Отправить тестовое уведомление",0xFFFFF2DC,()->{if(!Scheduler.notificationAllowed(this)){requestNotifications();return;}Event e=new Event();e.title="Тестовое уведомление";e.description="Так выглядит описание напоминания. В развёрнутом уведомлении помещается больше текста.";Scheduler.push(this,e,LocalDate.now(),false);toast("Тестовое уведомление отправлено");});
        settingsRow(list,R.drawable.ic_alarm,0xFF216BD4,"Проверка сигнала","Запустить тестовый сигнал",0xFFE5F0FF,()->{if(!Scheduler.notificationAllowed(this)){requestNotifications();return;}String id="test-"+UUID.randomUUID();Intent i=new Intent(this,AlarmService.class).putExtra("id",id).putExtra("date",LocalDate.now().toString()).putExtra("title","Тестовый сигнал");startForegroundService(i);startActivity(AlarmService.screenIntent(this,i));});
        settingsGroup(list,"Данные");
        settingsRow(list,R.drawable.ic_pref_backup,0xFF137666,"Резервное копирование","Создание и восстановление данных",0xFFE4F2EE,()->new AlertDialog.Builder(this).setTitle("Резервное копирование").setItems(new String[]{"Создать резервную копию","Восстановить из копии"},(d,n)->{if(n==0)exportBackup();else startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json"),22);}).setNegativeButton("Закрыть",null).show());
        settingsGroup(list,"Приложение");
        settingsRow(list,R.drawable.ic_pref_update,0xFF187353,"Обновление приложения",BuildConfig.VERSION_NAME,0xFFE6F3ED,()->new AlertDialog.Builder(this).setTitle("Обновление приложения").setMessage("Сборки доступны владельцу в приватном GitHub; вход выполняется в браузере.").setPositiveButton("Открыть сборки",(d,n)->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(BuildConfig.ACTIONS_URL)))).setNegativeButton("Закрыть",null).show());
        settingsRow(list,R.drawable.ic_pref_info,0xFF52627C,"О приложении","Название, версия и дата сборки",0xFFEBEFF5,()->{LinearLayout info=column();info.setPadding(dp(18),dp(10),dp(18),dp(10));ImageView emblem=new ImageView(this);emblem.setImageResource(R.drawable.ic_dharma);emblem.setContentDescription("DHARMA");info.addView(emblem,new LinearLayout.LayoutParams(dp(60),dp(60)));info.addView(text("Календарь напоминаний\n"+BuildConfig.VERSION_NAME+"\n"+BuildConfig.BUILD_DATE,15));new AlertDialog.Builder(this).setTitle("О приложении").setView(info).setPositiveButton("Закрыть",null).show();});
    }
    void settingsGroup(LinearLayout parent,String title){TextView label=text(title,13);label.setTypeface(null,Typeface.BOLD);label.setTextColor(0xFF67778E);label.setPadding(dp(4),dp(8),dp(4),dp(4));label.setContentDescription("Группа настроек: "+title);parent.addView(label);}
    void settingsRow(LinearLayout parent,int drawable,int tint,String title,String subtitle,int color,Runnable action){
        LinearLayout box=row();
        box.setPadding(dp(12),dp(6),dp(12),dp(6));
        box.setMinimumHeight(dp(60));
        // Join adjacent rows without changing the order used by accessibility and navigation.
        View previous=parent.getChildAt(parent.getChildCount()-1);
        boolean first=!(previous instanceof LinearLayout);
        if(!first) {
            boolean groupStart=parent.getChildCount()<2 ||
                    !(parent.getChildAt(parent.getChildCount()-2) instanceof LinearLayout);
            settingsSurface(previous,groupStart,false);
        }
        settingsSurface(box,first,true);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.topMargin=first?dp(3):dp(1);
        ImageView icon=new ImageView(this);
        icon.setImageResource(drawable);
        icon.setColorFilter(tint);
        icon.setPadding(dp(8),dp(8),dp(8),dp(8));
        GradientDrawable tile=background(color);
        tile.setCornerRadius(dp(12));
        icon.setBackground(tile);
        if(drawable==R.drawable.ic_alarm)icon.setContentDescription("Значок сигнала");
        else icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        box.addView(icon,new LinearLayout.LayoutParams(dp(40),dp(40)));
        LinearLayout labels=column();
        labels.setPadding(dp(11),0,dp(3),0);
        TextView heading=text(title,14.5f);
        heading.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        labels.addView(heading);
        TextView description=text(subtitle,12);
        description.setTextColor(0xFF596A80);
        labels.addView(description);
        box.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        ImageView arrow=new ImageView(this);
        arrow.setImageResource(R.drawable.ic_chevron_right);
        arrow.setColorFilter(0xFF718096);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        box.addView(arrow,new LinearLayout.LayoutParams(dp(18),dp(22)));
        box.setContentDescription(title);
        box.setFocusable(true);
        box.setOnClickListener(v->action.run());
        parent.addView(box,params);
    }

    private void settingsSurface(View row,boolean first,boolean last){
        float top=first?dp(19):0, bottom=last?dp(19):0;
        GradientDrawable surface=background(Color.WHITE);
        surface.setCornerRadii(new float[]{top,top,top,top,bottom,bottom,bottom,bottom});
        row.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x24216BD4),surface,null));
    }
    void productionSettings(){
        LinearLayout panel=column();panel.setPadding(dp(18),dp(8),dp(18),dp(8));TreeSet<Integer> loaded=new TreeSet<>(repo.official.keySet());panel.addView(text("Загруженные годы: "+(loaded.isEmpty()?"нет":loaded.toString()),14));panel.addView(text("Источник: XMLcalendar. Загруженные праздники и переносы доступны без интернета.",12));EditText year=new EditText(this);year.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);year.setText(Integer.toString(first.getYear()));panel.addView(year);for(int y:loaded){JSONObject data=repo.official.get(y);panel.addView(text(y+" · редакция "+calendarDate(data,false)+"\nПроверено: "+calendarDate(data,true),11));}
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Производственный календарь").setView(scroll).setPositiveButton("Загрузить / обновить",null).setNegativeButton("Закрыть",null).create();
        for(int y:loaded){int count=repo.pendingConflicts(y).size();if(count>0)panel.addView(button("Отложенные пересечения: "+y+" ("+count+")",()->{dialog.dismiss();resumeCalendarConflicts(y);}));}
        dialog.setOnShowListener(v->dialog.getButton(-1).setOnClickListener(b->{try{int y=Integer.parseInt(year.getText().toString());if(y<2026||y>2100)throw new Exception();dialog.dismiss();calendarSource(y);}catch(Exception error){year.setError("Год 2026–2100");}}));dialog.show();
    }
    void resumeCalendarConflicts(int year){
        repo=new Repository(this);if(repo.loadError!=null){message(repo.loadError);return;}List<LocalDate> pending=repo.pendingConflicts(year);
        if(pending.isEmpty()){toast("Отложенных пересечений нет");return;}calendarConflict(repo.official.get(year),pending,0);
    }
    String calendarDate(JSONObject data,boolean checked){try{LocalDate date=checked?Instant.parse(data.getString("checkedAt")).atZone(ZoneId.systemDefault()).toLocalDate():LocalDate.parse(data.getString("published"),DateTimeFormatter.ofPattern("uuuu.MM.dd"));return date.format(DATE);}catch(Exception error){return "—";}}
    static final String[] VIBRATION_NAMES={"Одна короткая","Одна длинная","Две коротких"};
    String textSizeName(){return repo.textScale==.85f?"Маленький":repo.textScale==1.15f?"Крупный":"Средний";}
    void soundSettings(){
        if(soundDialog!=null&&soundDialog.isShowing())return;
        soundPanel=column();soundPanel.setPadding(dp(16),dp(8),dp(16),dp(8));soundScroll=new ScrollView(this);soundScroll.addView(soundPanel);
        soundDialog=new AlertDialog.Builder(this).setTitle("Звук и вибрация").setView(soundScroll).setPositiveButton("Закрыть",null).create();
        soundDialog.setOnDismissListener(d->{soundDialog=null;soundPanel=null;soundScroll=null;});soundDialog.show();refreshSoundSettings();
    }
    void refreshSoundSettings(){
        if(soundPanel==null)return;
        int scroll=soundScroll.getScrollY();soundPanel.removeAllViews();Scheduler.channels(this);
        android.media.AudioManager audio=(android.media.AudioManager)getSystemService(AUDIO_SERVICE);NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        SignalPolicy.Mode mode=Scheduler.signalMode(this);String channelId=Scheduler.pushChannel(SignalPolicy.Mode.SOUND_AND_VIBRATION,repo);NotificationChannel push=nm.getNotificationChannel(channelId);
        String status=mode==SignalPolicy.Mode.QUIET?"Не беспокоить: звук и вибрация отключены":mode==SignalPolicy.Mode.VIBRATION?"Беззвучный режим: только вибрация":"Обычный режим: звук и вибрация";
        status+="\nУведомления: "+(!Scheduler.notificationAllowed(this)||!nm.areNotificationsEnabled()||push==null||push.getImportance()==NotificationManager.IMPORTANCE_NONE?"запрещены Android":"разрешены");
        status+="\nГромкость уведомлений телефона: "+audio.getStreamVolume(android.media.AudioManager.STREAM_NOTIFICATION)+" / "+audio.getStreamMaxVolume(android.media.AudioManager.STREAM_NOTIFICATION);
        status+="\nГромкость сигнала телефона: "+audio.getStreamVolume(android.media.AudioManager.STREAM_ALARM)+" / "+audio.getStreamMaxVolume(android.media.AudioManager.STREAM_ALARM);
        soundPanel.addView(text(status,13));
        settingsGroup(soundPanel,"PUSH-уведомления");
        Uri actualSound=push==null?null:push.getSound();
        soundPanel.addView(button("Мелодия PUSH: "+(actualSound==null?"Без звука":toneName(actualSound.toString(),true)),()->chooseTone(true)));
        soundPanel.addView(text("Звук PUSH: "+(actualSound==null?"выключен":"включён")+" · вибрация PUSH: "+(push!=null&&push.shouldVibrate()?"включена":"выключена"),12));
        soundPanel.addView(button("Настройки PUSH",()->openSettings(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID,channelId))));
        settingsGroup(soundPanel,"Сигнал");
        soundPanel.addView(button("Звук напоминания: "+signalSoundName(),this::chooseSignalSound));
        soundPanel.addView(button("Громкость сигнала: "+repo.signalVolume+"%",this::signalVolumeSettings));
        settingsGroup(soundPanel,"Общие параметры");
        soundPanel.addView(button("Вибрация уведомлений: "+VIBRATION_NAMES[repo.vibrationPattern],()->new AlertDialog.Builder(this).setTitle("Вибрация уведомлений").setSingleChoiceItems(VIBRATION_NAMES,repo.vibrationPattern,(d,n)->{repo.vibrationPattern=n;persist();d.dismiss();settingsChanged();}).setNegativeButton("Закрыть",null).show()));
        soundPanel.addView(text("Вибрация действует для PUSH и сигнала. Громкость зависит также от телефона. Беззвучный режим и «Не беспокоить» сохраняются.",13));
        soundPanel.addView(button("Восстановить стандартные настройки",this::restoreSoundDefaults));
        soundPanel.addView(text("По умолчанию: PUSH — короткий звонок; сигнал — звонок, громкость 100%; вибрация — две коротких.",12));
        soundPanel.addView(button("Громкость телефона",()->openSettings(new Intent(Settings.ACTION_SOUND_SETTINGS))));
        soundScroll.post(()->{if(soundScroll!=null)soundScroll.scrollTo(0,scroll);});
    }
    void settingsChanged(){Scheduler.channels(this);if(tab==2&&editor==null)render();refreshSoundSettings();}
    int nextPushRevision(){
        int next=repo.pushChannelRevision;
        NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        for(NotificationChannel channel:nm.getNotificationChannels())if(channel.getId().startsWith("reminders-v7-")||channel.getId().startsWith("vibration-v6-")||channel.getId().startsWith("reminders-v6-")||channel.getId().startsWith("vibration-v5-")){
            int at=channel.getId().lastIndexOf("-r");if(at>=0)try{next=Math.max(next,Integer.parseInt(channel.getId().substring(at+2)));}catch(NumberFormatException ignored){}
        }
        return Math.addExact(next,1);
    }
    void restoreSoundDefaults(){
        repo.pushSound="notification_chime";repo.signalSound="alarm_chime";repo.signalVolume=100;repo.vibrationPattern=2;repo.pushChannelRevision=nextPushRevision();persist();settingsChanged();toast("Стандартные настройки восстановлены");
    }
    String signalSoundName(){return toneName(repo.signalSound,false);}
    String toneName(String value,boolean push){
        if(value.equals("notification_chime")||value.equals(Scheduler.notificationSound(this).toString()))return "Короткий звонок";
        if(value.equals("alarm_chime"))return "Звонок";if(value.equals("signal_bell"))return "Колокольчик";if(value.equals("signal_soft"))return "Мягкий сигнал";
        try{android.media.Ringtone tone=android.media.RingtoneManager.getRingtone(this,Uri.parse(value));if(tone!=null)return tone.getTitle(this);}catch(RuntimeException ignored){}
        return "Мелодия телефона";
    }
    void chooseSignalSound(){chooseTone(false);}
    void chooseTone(boolean push){
        List<String> names=new ArrayList<>(push?Arrays.asList("Короткий звонок"):Arrays.asList("Звонок","Колокольчик","Мягкий сигнал"));
        List<String> values=new ArrayList<>(push?Arrays.asList("notification_chime"):Arrays.asList("alarm_chime","signal_bell","signal_soft"));
        android.media.RingtoneManager manager=new android.media.RingtoneManager(this);manager.setType(push?android.media.RingtoneManager.TYPE_NOTIFICATION:android.media.RingtoneManager.TYPE_ALARM|android.media.RingtoneManager.TYPE_NOTIFICATION|android.media.RingtoneManager.TYPE_RINGTONE);
        try(android.database.Cursor cursor=manager.getCursor()){int count=Math.min(cursor.getCount(),300);for(int n=0;n<count;n++)if(cursor.moveToPosition(n)){Uri uri=manager.getRingtoneUri(n);if(uri!=null){names.add(cursor.getString(android.media.RingtoneManager.TITLE_COLUMN_INDEX));values.add(uri.toString());}}}catch(RuntimeException unavailable){toast("Мелодии телефона недоступны; можно выбрать встроенную");}
        String selected=repo.signalSound;
        if(push){NotificationChannel channel=((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).getNotificationChannel(Scheduler.pushChannel(SignalPolicy.Mode.SOUND_AND_VIBRATION,repo));Uri uri=channel==null?null:channel.getSound();selected=uri==null?"":uri.equals(Scheduler.notificationSound(this))?"notification_chime":uri.toString();}
        if(!selected.isEmpty()&&!values.contains(selected)){names.add(toneName(selected,push));values.add(selected);}
        new AlertDialog.Builder(this).setTitle(push?"Мелодия PUSH":"Звук напоминания").setSingleChoiceItems(names.toArray(new String[0]),values.indexOf(selected),(d,n)->{if(push){repo.pushSound=values.get(n);repo.pushChannelRevision=nextPushRevision();}else repo.signalSound=values.get(n);persist();d.dismiss();settingsChanged();}).setNegativeButton("Закрыть",null).show();
    }
    void signalVolumeSettings(){
        LinearLayout panel=column();panel.setPadding(dp(18),dp(12),dp(18),dp(12));TextView label=text(repo.signalVolume+"%",18);panel.addView(label);SeekBar volume=new SeekBar(this);volume.setMax(100);volume.setProgress(repo.signalVolume);volume.setContentDescription("Громкость сигнала");panel.addView(volume);volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar bar,int value,boolean user){label.setText(value+"%");if(soundPreview!=null){soundPreview.stop();soundPreview=null;}}public void onStartTrackingTouch(SeekBar bar){}public void onStopTrackingTouch(SeekBar bar){}});
        panel.addView(text("0% — без звука. Вибрация сохраняется. Увеличьте громкость сигналов телефона, если мелодию не слышно.",13));
        Button listen=button("Прослушать",()->{if(soundPreview!=null)soundPreview.stop();soundPreview=new AlarmOutput(this);soundPreview.preview(Scheduler.signalMode(this),volume.getProgress());handler.postDelayed(()->{if(soundPreview!=null){soundPreview.stop();soundPreview=null;}},5000);});panel.addView(listen);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Громкость сигнала").setView(panel).setPositiveButton("Сохранить",(d,n)->{repo.signalVolume=volume.getProgress();persist();settingsChanged();}).setNegativeButton("Отмена",null).create();dialog.setOnDismissListener(d->{if(soundPreview!=null){soundPreview.stop();soundPreview=null;}});dialog.show();
    }
    void permissionSettings(){
        LinearLayout panel=column();panel.setPadding(dp(16),dp(8),dp(16),dp(8));AlarmManager am=(AlarmManager)getSystemService(ALARM_SERVICE);NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);panel.addView(text("Уведомления: "+(Scheduler.notificationAllowed(this)&&nm.areNotificationsEnabled()?"разрешены":"не разрешены")+"\nТочное время: "+(Build.VERSION.SDK_INT<31||am.canScheduleExactAlarms()?"разрешено":"нет, возможна задержка")+"\nПолноэкранный сигнал: "+(Build.VERSION.SDK_INT<34||nm.canUseFullScreenIntent()?"разрешён":"не разрешён"),14));panel.addView(button("Разрешить уведомления",this::requestNotifications));panel.addView(button("Разрешить точное время",()->{if(Build.VERSION.SDK_INT>=31)openSettings(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).setData(Uri.parse("package:"+getPackageName())));}));panel.addView(button("Полноэкранный сигнал",()->{if(Build.VERSION.SDK_INT>=34)openSettings(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).setData(Uri.parse("package:"+getPackageName())));}));panel.addView(button("Настройки приложения",()->openSettings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(Uri.parse("package:"+getPackageName())))));panel.addView(text("На Xiaomi разрешите автозапуск и фоновую работу, снимите ограничение батареи для приложения.",12));ScrollView scroll=new ScrollView(this);scroll.addView(panel);new AlertDialog.Builder(this).setTitle("Разрешения Android / Xiaomi").setView(scroll).setNegativeButton("Закрыть",null).show();
    }
    void requestNotifications(){if(Build.VERSION.SDK_INT>=33&&!Scheduler.notificationAllowed(this))requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},9);else openSettings(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}
    void openSettings(Intent i){try{startActivity(i);}catch(Exception e){toast("Раздел недоступен. Откройте настройки приложения вручную.");}}
    void calendarSource(int year){
        if(year<2026||year>2100){message("Год должен быть в пределах 2026–2100");return;}if(calendarLoading)return;calendarLoading=true;ProgressDialog progress=new ProgressDialog(this);progress.setMessage("Загружаем праздники на "+year+"…");progress.setIndeterminate(true);progress.setCancelable(false);progress.show();
        new Thread(()->{try{JSONObject calendar=new CalendarSource().fetch(year);handler.post(()->{if(isFinishing()||isDestroyed())return;calendarLoading=false;progress.dismiss();applyCalendar(calendar);});}catch(Exception error){handler.post(()->{if(isFinishing()||isDestroyed())return;calendarLoading=false;progress.dismiss();message("Не удалось загрузить календарь. "+(error.getMessage()==null?"Проверьте подключение к интернету.":error.getMessage())+"\nРанее сохранённые данные остаются доступными.");});}}).start();
    }
    void applyCalendar(JSONObject calendar){
        try{
            repo=new Repository(this);if(repo.loadError!=null)throw new IOException(repo.loadError);int year=calendar.getInt("year");JSONObject old=repo.official.get(year);boolean unchanged=old!=null&&old.optString("revision").equals(calendar.getString("revision"));JSONObject choices=calendar.getJSONObject("choices"),held=calendar.getJSONObject("held"),days=calendar.getJSONObject("days");List<LocalDate> conflicts=new ArrayList<>();
            for(LocalDate date:new TreeSet<>(repo.marks.keySet())){
                if(date.getYear()!=year)continue;String key=date.toString();Repository.Mark mark=repo.marks.get(date);JSONObject incoming=days.getJSONObject(key),oldDays=old==null?null:old.optJSONObject("days"),previous=oldDays==null?null:oldDays.optJSONObject(key),oldChoices=old==null?null:old.optJSONObject("choices");String choice=oldChoices==null?"":oldChoices.optString(key);boolean same=previous!=null&&previous.optInt("type")==incoming.optInt("type")&&previous.optString("name").equals(incoming.optString("name"));
                if(same&&(choice.equals("keep")||choice.equals("official"))){choices.put(key,choice);continue;}
                if(mark.type==incoming.getInt("type")&&(mark.type!=DayStyle.HOLIDAY||mark.name.equals(incoming.optString("name"))))continue;
                conflicts.add(date);choices.put(key,"later");JSONObject effective=repo.officialEntry(date);held.put(key,effective==null?JSONObject.NULL:new JSONObject(effective.toString()));
            }
            JSONObject previousData=repo.data();try{repo.official.put(year,calendar);repo.save();}catch(Exception error){repo.read(previousData,false);throw error;}render();
            if(conflicts.isEmpty()){toast(unchanged?"Уже обновлено":"Обновлено");return;}calendarConflict(calendar,conflicts,0);
        }catch(Exception error){message("Не удалось применить календарь: "+error.getMessage());}
    }
    void calendarConflict(JSONObject calendar,List<LocalDate> conflicts,int index){
        if(index==conflicts.size()){render();toast("Календарь обновлён. Личные пометки сохранены.");return;}LocalDate date=conflicts.get(index);Repository.Mark mark=repo.marks.get(date);JSONObject incoming=calendar.optJSONObject("days").optJSONObject(date.toString());String official=incoming.optInt("type")==DayStyle.HOLIDAY?incoming.optString("name"):incoming.optInt("type")==DayStyle.SHORT?"Сокращённый день":incoming.optInt("type")==DayStyle.WEEKEND?"Выходной день":"Рабочий день";String description=date.format(DATE)+"\nВаша пометка: "+(mark.type==DayStyle.HOLIDAY?mark.name:"Сокращённый день")+"\nПо календарю: "+official;if(incoming.optInt("type")==DayStyle.HOLIDAY)description+="\nОфициальный праздник останется красным. Ваша пометка сохраняется отдельно.";
        new AlertDialog.Builder(this).setTitle("Пересечение № "+(index+1)+" из "+conflicts.size()).setMessage(description).setPositiveButton("Применить официальную",(d,n)->calendarDecision(calendar,conflicts,index,"official")).setNegativeButton("Оставить мою отметку",(d,n)->calendarDecision(calendar,conflicts,index,"keep")).setNeutralButton("Решить позже",(d,n)->calendarDecision(calendar,conflicts,index,"later")).setCancelable(false).show();
    }
    void calendarDecision(JSONObject calendar,List<LocalDate> conflicts,int index,String choice){
        try{
            // onResume replaces the repository. Persist the current calendar,
            // rather than the detached JSON object captured by the dialog.
            Repository current=new Repository(this);if(current.loadError!=null)throw new IOException(current.loadError);JSONObject saved=current.official.get(calendar.getInt("year"));
            if(saved==null||!saved.optString("revision").equals(calendar.optString("revision")))throw new IOException("Календарь изменился. Откройте отложенные пересечения в настройках.");
            String key=conflicts.get(index).toString();if(current.marks.containsKey(conflicts.get(index)))saved.getJSONObject("choices").put(key,choice);current.save();repo=current;calendarConflict(saved,conflicts,index+1);
        }catch(Exception error){message("Не удалось сохранить решение: "+error.getMessage());}
    }
    void exportBackup(){try{backupText=repo.backup();startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE,"calendar-backup-"+LocalDate.now()+".json"),21);}catch(Exception ex){message("Не удалось создать копию: "+ex.getMessage());}}
    @Override protected void onActivityResult(int request,int result,Intent i){super.onActivityResult(request,result,i);if(result!=RESULT_OK||i==null||i.getData()==null)return;try{if(request==21){if(backupText==null)backupText=repo.backup();try(OutputStream out=getContentResolver().openOutputStream(i.getData(),"wt")){if(out==null)throw new IOException("Файл недоступен");out.write(backupText.getBytes(StandardCharsets.UTF_8));}toast("Резервная копия сохранена");}else if(request==22){String data;try(InputStream in=getContentResolver().openInputStream(i.getData());ByteArrayOutputStream out=new ByteArrayOutputStream()){if(in==null)throw new IOException("Файл недоступен");byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>10*1024*1024)throw new IOException("Размер копии превышает 10 МБ");out.write(buffer,0,n);}data=out.toString(StandardCharsets.UTF_8.name());}JSONObject parsed=Repository.verifyBackup(data);Repository validator=new Repository(this);validator.read(parsed,false);new AlertDialog.Builder(this).setTitle("Найдено событий/серий: "+parsed.getJSONArray("events").length()).setItems(new String[]{"Объединить данные","Заменить данные"},(d,n)->{if(n==1)new AlertDialog.Builder(this).setMessage("Заменить все текущие данные содержимым копии?").setPositiveButton("Заменить",(x,y)->restore(parsed,false)).setNegativeButton("Отмена",null).show();else restore(parsed,true);}).show();}}catch(Exception ex){message("Не удалось обработать копию: "+ex.getMessage());}}
    void restore(JSONObject data,boolean merge){try{repo.restore(data,merge);schedule();render();toast("Данные восстановлены");}catch(Exception ex){message("Данные не изменены: "+ex.getMessage());}}
    @Override public void onBackPressed(){if(editor!=null){if(editor.dirty())new AlertDialog.Builder(this).setMessage("Сохранить изменения?").setPositiveButton("Сохранить",(d,n)->editor.save()).setNegativeButton("Не сохранять",(d,n)->{editor=null;render();}).setNeutralButton("Отмена",null).show();else{editor=null;render();}}else if(!selection.isEmpty()){selection.clear();render();}else if(tab!=0){tab=0;render();}else super.onBackPressed();}
    void openEditor(Event original,LocalDate date,boolean only){editor=new Editor(original,date,only);editor.show();}

    final class Editor {
        final Event original;final LocalDate occurrence;final boolean only;Event model;EditText title,date,time,description,end;Spinner repeat;CompoundButton alarm;CheckBox forever,limited;LinearLayout earlyList;List<Long> early=new ArrayList<>();String initial;
        Editor(Event original,LocalDate occurrence,boolean only){this.original=original;this.occurrence=occurrence;this.only=only;model=original==null?new Event():original.copy();model.start=occurrence;if(only)model.repeat=Event.Repeat.NONE;early.addAll(model.earlyMinutes);}
        EditText field(LinearLayout parent,String label,String value,boolean multiline){
            LinearLayout box=card(parent,"");TextView caption=text(label,14);caption.setTypeface(null,Typeface.BOLD);caption.setTextColor(0xFF344B68);caption.setPadding(0,0,0,dp(7));box.addView(caption);
            EditText input=label.equals("Время")||label.equals("Дата")||label.equals("Дата окончания (включительно)")?new BoundedDateTimeEditText(MainActivity.this,label.equals("Время")):new EditText(MainActivity.this);
            input.setContentDescription(label);input.setText(value);input.setTextColor(0xFF243852);input.setHintTextColor(0xFF8A98A9);input.setTextSize(16*repo.textScale);input.setSingleLine(!multiline);input.setMinHeight(dp(multiline?96:52));input.setPadding(dp(12),dp(10),dp(12),dp(10));input.setBackground(outline(0xFFF8FBFF,12));if(multiline){input.setMinLines(3);input.setGravity(Gravity.TOP|Gravity.START);}box.addView(input,new LinearLayout.LayoutParams(-1,-2));return input;
        }
        void show(){LinearLayout page=column();page.setBackgroundColor(SURFACE);page.setPadding(dp(16),dp(12),dp(16),dp(8));page.setOnApplyWindowInsetsListener((v,insets)->{int bottom=Build.VERSION.SDK_INT>=30?Math.max(insets.getInsets(WindowInsets.Type.systemBars()).bottom,insets.getInsets(WindowInsets.Type.ime()).bottom):insets.getSystemWindowInsetBottom();page.setPadding(dp(16),insets.getSystemWindowInsetTop()+dp(8),dp(16),bottom+dp(8));return insets;});LinearLayout heading=row();Button back=plainButton("‹",()->onBackPressed());back.setTextSize(28);back.setContentDescription("Назад");heading.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));TextView editorTitle=centeredText(original==null?"Создание напоминания":"Изменить напоминание",17);editorTitle.setTypeface(null,Typeface.BOLD);weighted(heading,editorTitle);heading.addView(new View(MainActivity.this),new LinearLayout.LayoutParams(dp(48),dp(48)));page.addView(heading);ScrollView scroll=new ScrollView(MainActivity.this);LinearLayout fields=column();scroll.addView(fields);page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
            title=field(fields,"Название *",model.title,false);title.setHint("Что нужно сделать?");date=field(fields,"Дата",model.start.format(DATE),false);date.setHint("ДД.ММ.ГГГГ");date.setInputType(android.text.InputType.TYPE_CLASS_DATETIME|android.text.InputType.TYPE_DATETIME_VARIATION_DATE);pickerControl(date,"▦","Выбрать дату",()->pickDate(date));time=field(fields,"Время",model.time.format(TIME),false);time.setHint("ЧЧ:ММ");time.setInputType(android.text.InputType.TYPE_CLASS_DATETIME|android.text.InputType.TYPE_DATETIME_VARIATION_TIME);pickerControl(time,"◷","Выбрать время",()->{LocalTime t;try{t=LocalTime.parse(time.getText(),TIME);}catch(Exception e){t=LocalTime.of(9,0);}new TimePickerDialog(MainActivity.this,(v,h,m)->time.setText(LocalTime.of(h,m).format(TIME)),t.getHour(),t.getMinute(),true).show();});
            description=field(fields,"Описание",model.description,true);description.setHint("Дополнительная информация (необязательно)");description.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});TextView counter=text(description.length()+" / 500",10);counter.setGravity(Gravity.RIGHT);counter.setTextColor(0xFF8391A2);((LinearLayout)description.getParent()).addView(counter);description.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int b,int c){}public void onTextChanged(CharSequence s,int a,int b,int c){counter.setText(s.length()+" / 500");}public void afterTextChanged(Editable e){}});
            LinearLayout earlyBox=card(fields,"Предварительные уведомления");earlyList=column();earlyBox.addView(earlyList);renderEarly();earlyBox.addView(plainButton("+ Добавить интервал",this::addEarly));LinearLayout repeatBox=card(fields,"Повторение");repeat=new Spinner(MainActivity.this);repeat.setAdapter(new ArrayAdapter<>(MainActivity.this,android.R.layout.simple_spinner_dropdown_item,REPEATS));repeat.setSelection(model.repeat.ordinal());repeatBox.addView(repeat);limited=new CheckBox(MainActivity.this);limited.setText("До определённой даты");limited.setChecked(model.until!=null);limited.setTextSize(12*repo.textScale);repeatBox.addView(limited);end=field(fields,"Дата окончания (включительно)",model.until==null?(model.start.getYear()==2100?LocalDate.of(2100,12,31):model.start.plusYears(1)).format(DATE):model.until.format(DATE),false);end.setEnabled(limited.isChecked());LinearLayout endBox=(LinearLayout)end.getParent();pickerControl(end,"▦","Выбрать дату окончания",()->pickDate(end));endBox.setVisibility(limited.isChecked()?View.VISIBLE:View.GONE);limited.setOnCheckedChangeListener((v,checked)->{end.setEnabled(checked);endBox.setVisibility(checked?View.VISIBLE:View.GONE);});
            LinearLayout alarmBox=card(fields,"");LinearLayout alarmLine=row();alarmLine.setMinimumHeight(dp(52));ImageView alarmIcon=new ImageView(MainActivity.this);alarmIcon.setImageResource(R.drawable.ic_alarm);alarmIcon.setContentDescription("Значок сигнала");alarmLine.addView(alarmIcon,new LinearLayout.LayoutParams(dp(36),dp(36)));TextView alarmTitle=text("Сигнал",16);alarmTitle.setTypeface(null,Typeface.BOLD);alarmTitle.setPadding(dp(10),0,dp(8),0);weighted(alarmLine,alarmTitle);Switch toggle=new Switch(MainActivity.this);toggle.setShowText(false);toggle.setSplitTrack(false);toggle.setThumbTintList(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{ACCENT,0xFF8191A7}));toggle.setTrackTintList(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{0xFFB8D4F7,0xFFDFE5EE}));toggle.setContentDescription("Сигнал");toggle.setMinHeight(dp(48));alarm=toggle;alarm.setChecked(model.alarm);alarmLine.addView(alarm,new LinearLayout.LayoutParams(-2,-2));alarmLine.setOnClickListener(v->alarm.toggle());alarmBox.addView(alarmLine,new LinearLayout.LayoutParams(-1,-2));alarmBox.addView(text("Вместо основного PUSH. До трёх сигналов по 1 минуте через 30 минут.",13));forever=new CheckBox(MainActivity.this);forever.setText("Сохранить навсегда");forever.setChecked(model.forever);fields.addView(forever);Button saveButton=primaryButton("Сохранить",this::save);saveButton.setTextSize(17*repo.textScale);page.addView(saveButton,new LinearLayout.LayoutParams(-1,dp(50)));setContentView(page);initial=fingerprint();}
        void pickerControl(EditText input,String symbol,String description,Runnable action){
            LinearLayout box=(LinearLayout)input.getParent();int index=box.indexOfChild(input);box.removeView(input);LinearLayout line=row();line.addView(input,new LinearLayout.LayoutParams(0,-2,1));Button picker=button("Выбрать",action);picker.setTextSize(13*repo.textScale);picker.setTextColor(0xFF245B9C);picker.setBackground(outline(0xFFEAF3FF,12));picker.setContentDescription(description);LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(dp(86),dp(52));params.setMargins(dp(8),0,0,0);line.addView(picker,params);box.addView(line,index);
        }
        void pickDate(EditText input){LocalDate d;try{d=LocalDate.parse(input.getText(),DATE);}catch(Exception ex){d=LocalDate.now();}DatePickerDialog dialog=new DatePickerDialog(MainActivity.this,(v,y,m,n)->input.setText(LocalDate.of(y,m+1,n).format(DATE)),d.getYear(),d.getMonthValue()-1,d.getDayOfMonth());dialog.getDatePicker().setMinDate(LocalDate.of(2026,1,1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli());dialog.getDatePicker().setMaxDate(LocalDate.of(2100,12,31).atTime(23,59).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());dialog.show();}
        void renderEarly(){earlyList.removeAllViews();if(early.isEmpty())earlyList.addView(text("Нет предварительных уведомлений",13));for(long n:early)earlyList.addView(button("За "+n+" мин.  ×",()->{early.remove(n);renderEarly();}));}
        void addEarly(){String[] options={"30 минут","1 час","2 часа","3 часа","1 день","2 дня","3 дня","Свой интервал"};long[] minutes={30,60,120,180,1440,2880,4320};new AlertDialog.Builder(MainActivity.this).setTitle("Предварительное уведомление").setItems(options,(d,n)->{if(n<minutes.length)addInterval(minutes[n]);else{LinearLayout box=column();EditText number=new EditText(MainActivity.this);number.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);number.setHint("Количество");box.addView(number);Spinner unit=new Spinner(MainActivity.this);unit.setAdapter(new ArrayAdapter<>(MainActivity.this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Минуты","Часы","Дни"}));box.addView(unit);AlertDialog custom=new AlertDialog.Builder(MainActivity.this).setTitle("Свой интервал").setView(box).setPositiveButton("Добавить",null).setNegativeButton("Отмена",null).create();custom.setOnShowListener(v->custom.getButton(-1).setOnClickListener(b->{try{long amount=Long.parseLong(number.getText().toString());long result=Math.multiplyExact(amount,new long[]{1,60,1440}[unit.getSelectedItemPosition()]);if(result<=0||result>52596000)throw new Exception();addInterval(result);custom.dismiss();}catch(Exception ex){number.setError("Введите положительный интервал до 100 лет");}}));custom.show();}}).show();}
        void addInterval(long value){if(early.contains(value)){toast("Этот интервал уже добавлен");return;}if(early.size()>=50){toast("Можно добавить до 50 интервалов");return;}early.add(value);Collections.sort(early);renderEarly();}
        String fingerprint(){return title.getText()+"|"+date.getText()+"|"+time.getText()+"|"+description.getText()+"|"+repeat.getSelectedItemPosition()+"|"+limited.isChecked()+"|"+end.getText()+"|"+alarm.isChecked()+"|"+forever.isChecked()+"|"+early;}
        boolean dirty(){return !Objects.equals(initial,fingerprint());}
        JSONObject draft()throws JSONException{return new JSONObject().put("original",original==null?"":original.id).put("occurrence",occurrence.toString()).put("only",only).put("title",title.getText().toString()).put("date",date.getText().toString()).put("time",time.getText().toString()).put("description",description.getText().toString()).put("repeat",repeat.getSelectedItemPosition()).put("limited",limited.isChecked()).put("end",end.getText().toString()).put("alarm",alarm.isChecked()).put("forever",forever.isChecked()).put("early",new JSONArray(early));}
        void restore(JSONObject j)throws JSONException{title.setText(j.getString("title"));date.setText(j.getString("date"));time.setText(j.getString("time"));description.setText(j.getString("description"));repeat.setSelection(j.getInt("repeat"));limited.setChecked(j.getBoolean("limited"));end.setText(j.getString("end"));alarm.setChecked(j.getBoolean("alarm"));forever.setChecked(j.getBoolean("forever"));early.clear();JSONArray a=j.getJSONArray("early");for(int n=0;n<a.length();n++)early.add(a.getLong(n));renderEarly();}
        void save(){
            ((BoundedDateTimeEditText)date).normalize();((BoundedDateTimeEditText)time).normalize();((BoundedDateTimeEditText)end).normalize();
            Event e=model.copy();try{e.title=title.getText().toString().trim();e.start=LocalDate.parse(date.getText().toString(),DATE);e.time=LocalTime.parse(time.getText().toString(),TIME);e.description=description.getText().toString();e.repeat=Event.Repeat.values()[repeat.getSelectedItemPosition()];e.until=limited.isChecked()&&e.repeat!=Event.Repeat.NONE?LocalDate.parse(end.getText().toString(),DATE):null;e.alarm=alarm.isChecked();e.forever=forever.isChecked();e.earlyMinutes=new ArrayList<>(early);e.notBefore=null;e.validate();}catch(Exception ex){message(ex instanceof DateTimeParseException?"Проверьте дату (ДД.ММ.ГГГГ) и время (ЧЧ:ММ).":ex.getMessage());return;}
            JSONObject previous;try{previous=repo.data();}catch(Exception ex){message(ex.getMessage());return;}
            try{if(original==null)repo.events.add(e);else if(original.repeat==Event.Repeat.NONE){if(!e.start.equals(original.start)){Long done=e.completed.remove(original.start);if(done!=null)e.completed.put(e.start,done);}repo.events.remove(original);repo.events.add(e);}else if(only){original.suppressed.add(occurrence);e.id=UUID.randomUUID().toString();e.familyId=original.familyId;e.repeat=Event.Repeat.NONE;e.until=null;e.completed.clear();e.suppressed.clear();Long done=original.completed.remove(occurrence);if(done!=null)e.completed.put(e.start,done);repo.events.add(e);}else{LocalDate boundary=Recurrence.futureBoundary(original,LocalDateTime.now());if(boundary.getYear()>2100){message("Нет будущих дат в диапазоне 2026–2100");return;}if(e.until!=null&&e.until.isBefore(boundary)){message("Нет будущих дат: продлите дату окончания или измените отдельное событие.");return;}if(e.start.isBefore(boundary)&&!e.start.equals(occurrence)){message("Будущая часть серии должна начинаться не раньше "+boundary.format(DATE));return;}e.id=UUID.randomUUID().toString();e.familyId=original.familyId;if(e.start.equals(occurrence)&&e.repeat==original.repeat){e.start=original.start;e.notBefore=boundary;}else if(e.start.isBefore(boundary)){e.start=boundary;}e.completed.keySet().removeIf(d->d.isBefore(boundary));e.suppressed.removeIf(d->d.isBefore(boundary));if(!original.start.isBefore(boundary)||original.notBefore!=null&&!original.notBefore.isBefore(boundary))repo.events.remove(original);else if(original.until==null||original.until.isAfter(boundary.minusDays(1)))original.until=boundary.minusDays(1);e.validate();repo.events.add(e);}repo.save();}catch(Exception ex){try{repo.read(previous,false);}catch(Exception ignored){}message("Не удалось сохранить: "+ex.getMessage());return;}
            if(original!=null&&original.repeat==Event.Repeat.NONE&&!original.start.atTime(original.time).equals(e.start.atTime(e.time))&&e.start.atTime(e.time).isAfter(LocalDateTime.now()))getSharedPreferences("alarm-stop",0).edit().remove(Scheduler.key(e.id,e.start)).apply();editor=null;schedule();render();toast("Напоминание сохранено");
        }
    }
}

