package ru.dharma.calendar;

import android.content.*;
import android.graphics.Bitmap;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.*;
import org.junit.runner.RunWith;
import org.json.*;
import java.io.*;
import java.time.*;
import java.util.*;
import ru.dharma.calendar.core.*;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.*;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;

@RunWith(AndroidJUnit4.class)
public class AppTest {
    Context context;
    @Before public void reset()throws Exception{
        context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        // Compilation can outlast the emulator's screen timeout. Espresso needs
        // an awake, unlocked display before launching any ActivityScenario.
        unlockTestDisplay();
        // The emulator can oversleep between injected DOWN/UP events; keep a
        // short click from becoming a long press under runner CPU contention.
        shell("settings put secure long_press_timeout 1500");
        android.accessibilityservice.AccessibilityServiceInfo access=InstrumentationRegistry.getInstrumentation().getUiAutomation().getServiceInfo();access.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS|android.accessibilityservice.AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS|android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;InstrumentationRegistry.getInstrumentation().getUiAutomation().setServiceInfo(access);
        assertTrue("Test display must be awake",((android.os.PowerManager)context.getSystemService(Context.POWER_SERVICE)).isInteractive());
        assertFalse("Test display must be unlocked",((android.app.KeyguardManager)context.getSystemService(Context.KEYGUARD_SERVICE)).isKeyguardLocked());
        context.stopService(new Intent(context,AlarmService.class));InstrumentationRegistry.getInstrumentation().waitForIdleSync();context.getSharedPreferences("alarm-active",0).edit().clear().commit();
        context.deleteFile("calendar-v1.json");context.deleteFile("calendar-v1.json.bak");context.getSharedPreferences("alarm-stop",0).edit().clear().commit();
    }
    @Test public void backupRoundtripMergeAndInvalidImport()throws Exception{
        Repository repo=new Repository(context);Event e=new Event();e.title="Уникальная запись";e.repeat=Event.Repeat.MONTHLY;e.earlyMinutes=Arrays.asList(30L,1440L);e.completed.put(e.start,System.currentTimeMillis());repo.events.add(e);repo.marks.put(e.start,new Repository.Mark(DayStyle.HOLIDAY,"Мой праздник"));repo.colors.put(e.start,DayStyle.BLUE);repo.save();String backup=repo.backup();JSONObject data=Repository.verifyBackup(backup);repo.restore(data,true);repo.restore(data,true);assertEquals(1,repo.events.size());assertEquals(2,repo.events.get(0).earlyMinutes.size());assertEquals("Мой праздник",new Repository(context).marks.get(e.start).name);
        JSONObject invalid=new JSONObject(data.toString());invalid.getJSONArray("events").getJSONObject(0).put("title","");assertThrows(Exception.class,()->repo.restore(invalid,false));assertEquals("Уникальная запись",new Repository(context).events.get(0).title);assertThrows(Exception.class,()->Repository.verifyBackup(backup.replace("Уникальная запись","Подмена")));
    }
    @Test public void cleanupDoesNotRegenerateCompletedOccurrence(){Repository repo=new Repository(context);Event e=new Event();e.title="Серия";e.repeat=Event.Repeat.DAILY;e.start=LocalDate.now().minusDays(40);e.completed.put(e.start,e.start.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli());repo.events.add(e);repo.clean();repo.save();Repository restored=new Repository(context);assertTrue(restored.events.get(0).suppressed.contains(e.start));assertTrue(Recurrence.occurs(restored.events.get(0),LocalDate.now()));}
    @Test public void deleteSeriesAlsoDeletesOverrides(){Repository repo=new Repository(context);Event a=new Event();a.title="Серия";a.repeat=Event.Repeat.WEEKLY;Event b=new Event();b.familyId=a.familyId;b.title="Исключение";repo.events.add(a);repo.events.add(b);repo.deleteFamilies(Collections.singleton(b.id));assertTrue(repo.events.isEmpty());}
    @Test public void schedulingIsIdempotentAndCompletionCancels() {
        Repository repo=new Repository(context);Event e=new Event();e.title="Сигналы";e.start=LocalDate.now().plusDays(1);e.alarm=true;e.earlyMinutes=Arrays.asList(30L,60L);repo.events.add(e);repo.save();Scheduler.reschedule(context);
        Set<String> first=new HashSet<>(context.getSharedPreferences("schedule",0).getStringSet("uris",Collections.emptySet()));assertEquals(6,first.size());assertEquals(0,first.stream().filter(s->s.contains("/push/")).count());Scheduler.reschedule(context);assertEquals(first,context.getSharedPreferences("schedule",0).getStringSet("uris",Collections.emptySet()));repo.complete(new Repository.Occurrence(e,e.start),true);Scheduler.reschedule(context);assertEquals(1,context.getSharedPreferences("schedule",0).getStringSet("uris",Collections.emptySet()).size());
    }
    @Test public void createSearchCompleteAndScreenshots()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            onView(withContentDescription("Добавить напоминание на сегодня")).perform(click());onView(withHint("Что нужно сделать?")).perform(replaceText("Проверка сценария"),closeSoftKeyboard());onView(withText("Сохранить")).perform(click());navigate("Напоминания");onView(withHint("Название, описание или дата")).check((view,error)->{if(error!=null)throw error;assertNotNull(((android.widget.EditText)view).getCompoundDrawablesRelative()[0]);});screenshot("reminders-search-empty");onView(withHint("Название, описание или дата")).perform(replaceText("Проверка сценария"),closeSoftKeyboard());onView(withContentDescription("Напоминание: Проверка сценария, "+LocalDate.now().format(MainActivity.DATE))).check(matches(isDisplayed()));screenshot("reminders-manager");onView(withContentDescription("Напоминание: Проверка сценария, "+LocalDate.now().format(MainActivity.DATE))).perform(click());onView(withText("Выполнено")).perform(click());assertTrue(new Repository(context).events.get(0).completed.containsKey(LocalDate.now()));
            awaitWindowFocus(activity);navigate("Календарь");screenshot("calendar-1");onView(withText("3 мес.")).perform(click());screenshot("calendar-3");onView(withText("6 мес.")).perform(click());screenshot("calendar-6");onView(withText("12 мес.")).perform(click());screenshot("calendar-12");navigate("Настройки");screenshot("settings");
        }
    }
    @Test public void releaseMetadataAndAboutScreen()throws Exception{
        assertEquals("release",BuildConfig.BUILD_TYPE);assertFalse(BuildConfig.DEBUG);
        assertEquals(0,context.getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE);
        assertEquals("ver.1.0.11",BuildConfig.VERSION_NAME);assertEquals(26,BuildConfig.VERSION_CODE);
        assertTrue(BuildConfig.BUILD_DATE.matches("[0-9]{2}\\.[0-9]{2}\\.[0-9]{4}"));LocalDate.parse(BuildConfig.BUILD_DATE,MainActivity.DATE);
        try(ActivityScenario<MainActivity> activity=launchMain()){
            navigate("Настройки");onView(withContentDescription("О приложении")).perform(scrollTo(),click());
            onView(withText("Календарь напоминаний\n"+BuildConfig.VERSION_NAME+"\n"+BuildConfig.BUILD_DATE)).inRoot(isDialog()).check(matches(isDisplayed()));screenshot("release-about");
        }
    }
    @Test public void dayPanelControlsAndStatusWorkAtAllTextSizes()throws Exception{
        LocalDate date=LocalDate.now().plusDays(7);
        try(ActivityScenario<MainActivity> activity=launchMain()){
            for(float scale:new float[]{.85f,1f,1.15f}){
                activity.onActivity(a->{a.repo.textScale=scale;a.showDay(date);});
                onView(withContentDescription("Закрыть окно дня")).inRoot(isDialog()).check(matches(isDisplayed()));
                onView(withContentDescription("Добавить напоминание на выбранную дату")).inRoot(isDialog()).check(matches(isDisplayed()));
                onView(withText("Нет напоминаний")).inRoot(isDialog()).check(matches(isDisplayed()));
                onView(withContentDescription("Добавить напоминание на выбранную дату")).inRoot(isDialog()).check((view,error)->{
                    if(error!=null)throw error;android.view.ViewGroup heading=(android.view.ViewGroup)view.getParent();android.view.View title=heading.getChildAt(0);int[] titlePos=new int[2],addPos=new int[2];title.getLocationOnScreen(titlePos);view.getLocationOnScreen(addPos);assertEquals(12,Math.round((addPos[0]-titlePos[0]-title.getWidth())/context.getResources().getDisplayMetrics().density));assertTrue(view.getRight()<=heading.getWidth());assertTrue(view.getWidth()>=48*context.getResources().getDisplayMetrics().density-1);
                });
                if(scale==1.15f)screenshot("day-panel-empty-large");
                onView(withContentDescription("Закрыть окно дня")).inRoot(isDialog()).perform(click());activity.onActivity(a->assertFalse(a.dayDialog.isShowing()));
            }
            activity.onActivity(a->a.showDay(date));onView(withText("Сокращённый")).inRoot(isDialog()).perform(click());onView(withText("Сокращённый")).inRoot(isDialog()).check(matches(isSelected()));assertEquals(DayStyle.SHORT,new Repository(context).dayType(date));
            onView(withContentDescription("Добавить напоминание на выбранную дату")).inRoot(isDialog()).perform(click());activity.onActivity(a->{assertFalse(a.dayDialog.isShowing());assertNotNull(a.editor);});
            onView(withHint("Что нужно сделать?")).perform(replaceText("Создано из дня"),closeSoftKeyboard());onView(withText("Сохранить")).perform(click());assertEquals(date,new Repository(context).events.get(0).start);
            activity.onActivity(a->a.showDay(date));onView(withText("09:00  Создано из дня")).inRoot(isDialog()).perform(click());onView(withText("Изменить")).inRoot(isDialog()).check(matches(isDisplayed()));
        }
    }
    @Test public void dayPaletteShowsColorsAndPersistsSelection()throws Exception{
        LocalDate date=LocalDate.now().plusDays(1);while(date.getDayOfWeek().getValue()>5)date=date.plusDays(1);final LocalDate day=date;
        Repository repo=new Repository(context);Event event=new Event();event.start=day;event.title="Проверка палитры";repo.events.add(event);repo.save();
        String[] names={"Голубой","Лавандовый","Мятный","Персиковый","Розовый"};int[] colors={DayStyle.BLUE,0xFFE7E0F6,0xFFDEEFE3,0xFFFFE8D9,0xFFF5DFED};
        try(ActivityScenario<MainActivity> activity=launchMain()){
            onView(withText("Напоминания текущего месяца")).check(matches(isDisplayed()));activity.onActivity(a->{a.repo.textScale=1.15f;a.showDay(day);});
            for(int n=0;n<names.length;n++){
                onView(withText("Цвет дня")).inRoot(isDialog()).perform(scrollTo(),click());
                for(String name:names)onView(withContentDescription(name)).inRoot(isDialog()).check(matches(isDisplayed()));
                if(n==0){onView(withContentDescription("Голубой")).inRoot(isDialog()).check(matches(isSelected()));screenshot("day-palette-large");}
                onView(withContentDescription(names[n])).inRoot(isDialog()).perform(click());assertEquals(Integer.valueOf(colors[n]),new Repository(context).colors.get(day));
                onView(withText("Цвет дня")).inRoot(isDialog()).perform(scrollTo(),click());onView(withContentDescription(names[n])).inRoot(isDialog()).check(matches(isSelected()));onView(withText("Отмена")).inRoot(isDialog()).perform(click());assertEquals(Integer.valueOf(colors[n]),new Repository(context).colors.get(day));
            }
            activity.recreate();activity.onActivity(a->a.showDay(day));onView(withText("Цвет дня")).inRoot(isDialog()).perform(scrollTo(),click());onView(withContentDescription("Розовый")).inRoot(isDialog()).check(matches(isSelected()));screenshot("day-palette-selected");onView(withText("Отмена")).inRoot(isDialog()).perform(click());
            activity.onActivity(a->{a.repo.marks.put(day,new Repository.Mark(DayStyle.SHORT,""));a.persist();a.refreshDay(day);});onView(withText("Цвет дня")).inRoot(isDialog()).check(matches(org.hamcrest.Matchers.not(isEnabled())));
        }
    }
    @Test public void dayColorRemainsVisibleWithoutActiveReminders()throws Exception{
        LocalDate date=LocalDate.now().plusDays(1);while(date.getDayOfWeek().getValue()>5)date=date.plusDays(1);final LocalDate day=date;
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->{a.repo.textScale=1.15f;a.showDay(day);});
            onView(withContentDescription("Выбрать цвет дня")).inRoot(isDialog()).check(matches(org.hamcrest.Matchers.allOf(isDisplayed(),isEnabled())));
            screenshot("day-color-empty");onView(withText("Цвет дня")).inRoot(isDialog()).perform(scrollTo(),click());
            onView(withContentDescription("Мятный")).inRoot(isDialog()).perform(click());assertEquals(Integer.valueOf(0xFFDEEFE3),new Repository(context).colors.get(day));
            activity.onActivity(a->assertEquals(android.graphics.Color.WHITE,DayStyle.color(a.repo.dayType(day),a.repo.activeCount(day),a.repo.colors.get(day))));
            activity.recreate();activity.onActivity(a->a.showDay(day));onView(withText("Цвет дня")).inRoot(isDialog()).perform(scrollTo(),click());onView(withContentDescription("Мятный")).inRoot(isDialog()).check(matches(isSelected()));onView(withText("Отмена")).inRoot(isDialog()).perform(click());
            Event event=new Event();event.start=day;event.time=LocalTime.of(23,59);event.title="Цвет выбран заранее";
            activity.onActivity(a->{a.repo.events.add(event);a.persist();a.refreshDay(day);assertEquals(0xFFDEEFE3,DayStyle.color(a.repo.dayType(day),a.repo.activeCount(day),a.repo.colors.get(day)));a.repo.complete(new Repository.Occurrence(event,day),true);a.refreshDay(day);});
            onView(withText("Цвет дня")).inRoot(isDialog()).check(matches(isEnabled())).perform(scrollTo(),click());onView(withContentDescription("Персиковый")).inRoot(isDialog()).perform(click());assertEquals(Integer.valueOf(0xFFFFE8D9),new Repository(context).colors.get(day));
            LocalDate weekend=day.with(java.time.temporal.TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));activity.onActivity(a->a.showDay(weekend));onView(withText("Цвет дня")).inRoot(isDialog()).check(matches(org.hamcrest.Matchers.not(isEnabled())));onView(withText("У выходного дня цвет фиксированный")).inRoot(isDialog()).check(matches(isDisplayed()));
            activity.onActivity(a->{a.repo.marks.put(day,new Repository.Mark(DayStyle.HOLIDAY,"Мой праздник"));a.persist();a.showDay(day);});onView(withText("Цвет дня")).inRoot(isDialog()).check(matches(org.hamcrest.Matchers.not(isEnabled())));onView(withText("У праздника цвет фиксированный")).inRoot(isDialog()).check(matches(isDisplayed()));screenshot("day-color-fixed");
        }
    }
    @Test public void officialHolidayPanelLocksStatusAndScrollsReminders()throws Exception{
        LocalDate date=LocalDate.of(2026,1,1);Repository repo=new Repository(context);repo.official.put(2026,CalendarSource.parse(calendarFixture(2026),2026));repo.textScale=1.15f;
        for(int n=0;n<18;n++){Event event=new Event();event.start=date;event.time=LocalTime.of(9,n);event.title="Запись праздника "+n;event.forever=true;repo.events.add(event);}repo.save();
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->a.showDay(date));
            for(String label:new String[]{"Обычный","Праздник","Сокращённый"})onView(withText(label)).inRoot(isDialog()).check(matches(org.hamcrest.Matchers.allOf(isDisplayed(),org.hamcrest.Matchers.not(isEnabled()))));
            onView(withText("Праздник")).inRoot(isDialog()).check(matches(isSelected()));onView(withText("Официальный праздник: статус защищён")).check(doesNotExist());
            screenshot("day-panel-official-holiday");
            onView(withText("09:17  Запись праздника 17")).inRoot(isDialog()).perform(scrollTo()).check(matches(isDisplayed()));onView(withContentDescription("Закрыть окно дня")).inRoot(isDialog()).check(matches(isDisplayed()));
            activity.onActivity(a->{android.view.View decor=a.dayDialog.getWindow().getDecorView();assertTrue("Panel must stay below 90% of display",decor.getHeight()<=a.getResources().getDisplayMetrics().heightPixels*.9);});screenshot("day-panel-long-list");
            onView(withContentDescription("Закрыть окно дня")).inRoot(isDialog()).perform(click());assertEquals(DayStyle.HOLIDAY,new Repository(context).dayType(date));assertTrue(new Repository(context).marks.isEmpty());
            activity.onActivity(a->a.showDay(date));onView(withContentDescription("Добавить напоминание на выбранную дату")).inRoot(isDialog()).perform(click());activity.onActivity(a->assertNotNull(a.editor));
        }
    }
    @Test public void cancelDirtyEditorRetainsNoEvent(){try(ActivityScenario<MainActivity> activity=launchMain()){onView(withContentDescription("Добавить напоминание на сегодня")).perform(click());onView(withHint("Что нужно сделать?")).perform(replaceText("Черновик"),closeSoftKeyboard());onView(withContentDescription("Назад")).perform(click());onView(withText("Не сохранять")).perform(click());assertTrue(new Repository(context).events.isEmpty());}}
    @Test public void alarmScreenStopsOnlyItsOccurrence()throws Exception{
        String id="test-ui-alarm";String date=LocalDate.now().toString();InstrumentationRegistry.getInstrumentation().getUiAutomation().grantRuntimePermission(context.getPackageName(),android.Manifest.permission.POST_NOTIFICATIONS);
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->{Intent service=new Intent(a,AlarmService.class).putExtra("id",id).putExtra("date",date).putExtra("title","Проверка сигнала").putExtra("description","Полное описание события без сокращения");a.startForegroundService(service);});
            Intent screen=new Intent(context,AlarmActivity.class).putExtra("id",id).putExtra("date",date).putExtra("title","Проверка сигнала").putExtra("description","Полное описание события без сокращения");
            try(ActivityScenario<AlarmActivity> alarm=ActivityScenario.launch(screen)){
                awaitWindowFocus(alarm);
                onView(withText("Выключить")).check(matches(isDisplayed()));onView(withText("Полное описание события без сокращения")).check(matches(isDisplayed()));screenshot("alarm");ru.dharma.calendar.core.SignalPolicy.Mode mode=Scheduler.signalMode(context);android.content.SharedPreferences output=context.getSharedPreferences("alarm-output",0);if(mode==SignalPolicy.Mode.SOUND_AND_VIBRATION)assertTrue("Alarm service must start audio playback",output.getBoolean("soundStarted",false));if(mode!=SignalPolicy.Mode.QUIET&&((android.os.Vibrator)context.getSystemService(Context.VIBRATOR_SERVICE)).hasVibrator())assertTrue("Alarm vibration must be requested",output.getBoolean("vibrationRequested",false));onView(withText("Выключить")).perform(click());assertTrue(context.getSharedPreferences("alarm-stop",0).getBoolean(id+"/"+date,false));InstrumentationRegistry.getInstrumentation().waitForIdleSync();assertEquals("",context.getSharedPreferences("alarm-active",0).getString("key",""));
            }
        }
    }
    @Test public void calendarNeverLeavesSupportedYears()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->{a.first=YearMonth.of(2100,12);a.scale=1;a.render();});onView(withText("6 мес.")).perform(click());activity.onActivity(a->assertEquals(2100,a.first.plusMonths(a.scale-1).getYear()));onView(withContentDescription("Следующий блок месяцев")).perform(click());activity.onActivity(a->assertEquals(2100,a.first.plusMonths(a.scale-1).getYear()));onView(withText("12 мес.")).perform(click());screenshot("calendar-2100");activity.onActivity(a->{a.first=YearMonth.of(2026,1);a.scale=1;a.render();});onView(withContentDescription("Предыдущий блок месяцев")).perform(click());activity.onActivity(a->assertEquals(YearMonth.of(2026,1),a.first));
        }
    }
    @Test public void editingSeriesPreservesAlreadyPassedToday(){
        Repository repo=new Repository(context);Event e=new Event();e.title="Старое название";e.start=LocalDate.now().minusDays(2);e.time=LocalTime.MIDNIGHT;e.repeat=Event.Repeat.DAILY;e.completed.put(LocalDate.now().minusDays(1),System.currentTimeMillis());repo.events.add(e);repo.save();
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->a.openEditor(a.repo.find(e.id),LocalDate.now(),false));onView(withHint("Что нужно сделать?")).perform(replaceText("Новое название"),closeSoftKeyboard());onView(withText("Сохранить")).perform(click());Repository result=new Repository(context);assertEquals(2,result.events.size());Event old=result.find(e.id);assertEquals(LocalDate.now(),old.until);assertEquals("Старое название",old.title);assertTrue(old.completed.containsKey(LocalDate.now().minusDays(1)));Event future=result.events.stream().filter(x->!x.id.equals(e.id)).findFirst().get();assertFalse(Recurrence.occurs(future,LocalDate.now()));assertTrue(Recurrence.occurs(future,LocalDate.now().plusDays(1)));activity.onActivity(a->{a.tab=1;a.section=2;a.render();});onView(withText("Новое название")).check(matches(isDisplayed()));onView(withText("Не выполнено")).check(doesNotExist());onView(withText("Новое название")).perform(click());onView(withText(LocalDate.now().plusDays(1).format(MainActivity.DATE)+" · 00:00")).check(matches(isDisplayed()));onView(withText("Закрыть")).perform(click());
        }
    }
    @Test public void movingStoppedAlarmToFutureEnablesItsSignals(){
        org.junit.Assume.assumeTrue(LocalTime.now().isBefore(LocalTime.of(23,59)));Repository repo=new Repository(context);Event e=new Event();e.title="Перенести сигнал";e.time=LocalTime.MIDNIGHT;e.alarm=true;repo.events.add(e);repo.save();context.getSharedPreferences("alarm-stop",0).edit().putBoolean(Scheduler.key(e.id,e.start),true).commit();
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->a.openEditor(a.repo.find(e.id),e.start,false));onView(withText("00:00")).perform(replaceText("23:59"));androidx.test.espresso.Espresso.closeSoftKeyboard();onView(withText("Сохранить")).perform(click());assertFalse(Scheduler.stopped(context,e.id,e.start));assertEquals(LocalTime.of(23,59),new Repository(context).find(e.id).time);
        }
    }
    @Test public void editingWholeSeriesFromHistoryUsesCurrentTemplate(){
        Repository repo=new Repository(context);Event past=new Event();past.title="История серии";past.start=LocalDate.now().minusDays(2);past.time=LocalTime.MIDNIGHT;past.repeat=Event.Repeat.DAILY;past.until=LocalDate.now().minusDays(1);Event current=past.copy();current.id=UUID.randomUUID().toString();current.title="Текущая серия";current.until=null;current.notBefore=LocalDate.now();repo.events.add(past);repo.events.add(current);repo.save();
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->a.showEvent(new Repository.Occurrence(a.repo.find(past.id),LocalDate.now().minusDays(1))));onView(withText("Изменить")).inRoot(isDialog()).perform(click());onView(withText("Всю серию (будущие даты)")).inRoot(isDialog()).perform(click());onView(withHint("Что нужно сделать?")).check(matches(withText("Текущая серия"))).perform(replaceText("Будущая серия"),closeSoftKeyboard());onView(withText("Сохранить")).perform(click());Repository result=new Repository(context);assertEquals("История серии",result.find(past.id).title);assertEquals(LocalDate.now().minusDays(1),result.find(past.id).until);assertTrue(result.occurrences(LocalDate.now().plusDays(1),LocalDate.now().plusDays(1)).stream().anyMatch(o->o.event.title.equals("Будущая серия")));
        }
    }
    @Test public void interruptedAtomicWriteRecoversBackupFile(){Repository repo=new Repository(context);Event e=new Event();e.title="Восстановить запись";repo.events.add(e);repo.save();File base=new File(context.getFilesDir(),"calendar-v1.json");File backup=new File(context.getFilesDir(),"calendar-v1.json.bak");assertTrue(base.renameTo(backup));Repository restored=new Repository(context);assertNull(restored.loadError);assertEquals("Восстановить запись",restored.find(e.id).title);assertTrue(base.exists());}
    @Test public void productionCalendarParsesHolidaysTransfersAndShortDays()throws Exception{
        JSONObject calendar=CalendarSource.parse(calendarFixture(2026),2026);Repository repo=new Repository(context);repo.official.put(2026,calendar);repo.save();Repository loaded=new Repository(context);
        assertEquals(365,calendar.getJSONObject("days").length());assertEquals(DayStyle.HOLIDAY,loaded.dayType(LocalDate.of(2026,1,7)));assertEquals("Рождество Христово",loaded.dayName(LocalDate.of(2026,1,7)));assertEquals(DayStyle.WEEKEND,loaded.dayType(LocalDate.of(2026,1,9)));assertEquals(DayStyle.WEEKEND,loaded.dayType(LocalDate.of(2026,12,31)));assertEquals(DayStyle.SHORT,loaded.dayType(LocalDate.of(2026,11,3)));assertEquals(DayStyle.WORK,loaded.dayType(LocalDate.of(2026,11,5)));
        repo.official.put(2027,CalendarSource.parse(calendarFixture(2027),2027));repo.save();assertEquals(DayStyle.SHORT,new Repository(context).dayType(LocalDate.of(2027,2,20)));assertEquals(DayStyle.WEEKEND,new Repository(context).dayType(LocalDate.of(2027,2,22)));
    }
    @Test public void productionCalendarRejectsWrongYearDuplicateAndEntityDocuments()throws Exception{
        String xml=calendarFixture(2026);assertThrows(Exception.class,()->CalendarSource.parse(xml,2027));assertThrows(Exception.class,()->CalendarSource.parse(xml.replace("<days>","<days><day d=\"01.01\" t=\"1\" h=\"1\"/>"),2026));assertThrows(Exception.class,()->CalendarSource.parse("<!DOCTYPE calendar SYSTEM 'file:///private'>"+xml,2026));assertThrows(Exception.class,()->CalendarSource.parse("<calendar year=\"2026\" country=\"ru\" lang=\"ru\" date=\"2026.01.01\"/>",2026));
    }
    @Test public void calendarConflictsPreserveEventsAndPersonalMarksThroughBackup()throws Exception{
        Repository repo=new Repository(context);Event event=new Event();event.title="Не потерять событие";repo.events.add(event);repo.marks.put(LocalDate.of(2026,1,1),new Repository.Mark(DayStyle.SHORT,""));repo.marks.put(LocalDate.of(2026,1,12),new Repository.Mark(DayStyle.HOLIDAY,"Мой выходной"));repo.marks.put(LocalDate.of(2026,1,13),new Repository.Mark(DayStyle.SHORT,""));repo.save();JSONObject calendar=CalendarSource.parse(calendarFixture(2026),2026);
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->a.applyCalendar(calendar));onView(withText("Пересечение № 1 из 3")).inRoot(isDialog()).check(matches(isDisplayed()));onView(withText("Оставить мою отметку")).inRoot(isDialog()).perform(click());onView(withText("Пересечение № 2 из 3")).inRoot(isDialog()).check(matches(isDisplayed()));onView(withText("Применить официальную")).inRoot(isDialog()).perform(click());onView(withText("Пересечение № 3 из 3")).inRoot(isDialog()).check(matches(isDisplayed()));onView(withText("Решить позже")).inRoot(isDialog()).perform(click());
        }
        Repository loaded=new Repository(context);assertEquals(3,loaded.marks.size());assertEquals(event.title,loaded.find(event.id).title);assertEquals(DayStyle.HOLIDAY,loaded.dayType(LocalDate.of(2026,1,1)));assertEquals(DayStyle.WORK,loaded.dayType(LocalDate.of(2026,1,12)));assertEquals(DayStyle.SHORT,loaded.dayType(LocalDate.of(2026,1,13)));String backup=loaded.backup();loaded.restore(Repository.verifyBackup(backup),false);assertEquals(DayStyle.WORK,loaded.dayType(LocalDate.of(2026,1,12)));assertEquals(DayStyle.SHORT,loaded.dayType(LocalDate.of(2026,1,13)));
    }
    @Test public void downloadCalendarButtonPersistsHttpsDataForOfflineUse()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->{a.first=YearMonth.of(2026,10);a.render();});onView(withContentDescription("Загрузить производственный календарь")).perform(click());java.util.concurrent.atomic.AtomicBoolean loaded=new java.util.concurrent.atomic.AtomicBoolean();long deadline=android.os.SystemClock.uptimeMillis()+45000;
            do{activity.onActivity(a->loaded.set(a.repo.official.containsKey(2026)&&!a.calendarLoading));if(loaded.get())break;android.os.SystemClock.sleep(100);}while(android.os.SystemClock.uptimeMillis()<deadline);assertTrue("Calendar must download over HTTPS from the app button",loaded.get());InstrumentationRegistry.getInstrumentation().waitForIdleSync();screenshot("calendar-holidays");navigate("Настройки");screenshot("settings-calendar-loaded");
        }
        Repository offline=new Repository(context);assertEquals(DayStyle.HOLIDAY,offline.dayType(LocalDate.of(2026,11,4)));assertEquals("День народного единства",offline.dayName(LocalDate.of(2026,11,4)));assertTrue(offline.official.get(2026).getString("source").startsWith("https://"));assertEquals(64,offline.official.get(2026).getString("revision").length());
    }
    @Test public void calendarDecisionSurvivesReturnFromBackground()throws Exception{
        LocalDate date=LocalDate.of(2026,1,12);Repository repo=new Repository(context);repo.marks.put(date,new Repository.Mark(DayStyle.HOLIDAY,"Личный праздник"));repo.save();JSONObject calendar=CalendarSource.parse(calendarFixture(2026),2026);
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->a.applyCalendar(calendar));activity.moveToState(androidx.lifecycle.Lifecycle.State.CREATED);activity.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            onView(withText("Применить официальную")).inRoot(isDialog()).perform(click());
        }
        Repository restored=new Repository(context);assertEquals("official",restored.official.get(2026).getJSONObject("choices").getString(date.toString()));assertEquals(DayStyle.WORK,restored.dayType(date));assertEquals("Личный праздник",restored.marks.get(date).name);assertTrue(restored.pendingConflicts(2026).isEmpty());
    }
    @Test public void deferredCalendarConflictsCanBeResolvedOfflineAfterRestart()throws Exception{
        LocalDate date=LocalDate.of(2026,1,12);Repository repo=new Repository(context);repo.marks.put(date,new Repository.Mark(DayStyle.HOLIDAY,"Личный праздник"));Event event=new Event();event.title="Сохранить событие";repo.events.add(event);repo.save();JSONObject calendar=CalendarSource.parse(calendarFixture(2026),2026);
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->a.applyCalendar(calendar));onView(withText("Решить позже")).inRoot(isDialog()).perform(click());
        }
        assertEquals(Collections.singletonList(date),new Repository(context).pendingConflicts(2026));
        try(ActivityScenario<MainActivity> activity=launchMain()){
            navigate("Настройки");onView(withContentDescription("Производственный календарь")).perform(click());onView(withText("Отложенные пересечения: 2026 (1)")).inRoot(isDialog()).perform(scrollTo(),click());onView(withText("Применить официальную")).inRoot(isDialog()).perform(click());
        }
        Repository restored=new Repository(context);assertTrue(restored.pendingConflicts(2026).isEmpty());assertEquals(DayStyle.WORK,restored.dayType(date));assertEquals("Личный праздник",restored.marks.get(date).name);assertEquals(event.title,restored.find(event.id).title);
    }
    @Test public void yearPickerRemainsAtScreenCenterForEveryTextSize()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            for(float size:new float[]{.85f,1f,1.15f}){
                activity.onActivity(a->{a.repo.textScale=size;a.scale=12;a.first=YearMonth.of(a.first.getYear(),1);a.render();});InstrumentationRegistry.getInstrumentation().waitForIdleSync();android.os.SystemClock.sleep(300);
                activity.onActivity(a->{ArrayList<android.view.View> views=new ArrayList<>();a.root.findViewsWithText(views,"Выбрать месяц и год",android.view.View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);assertEquals(1,views.size());android.graphics.Rect bounds=new android.graphics.Rect();assertTrue(views.get(0).getGlobalVisibleRect(bounds));assertEquals(a.getResources().getDisplayMetrics().widthPixels/2,bounds.centerX(),a.dp(1));views.clear();a.root.findViewsWithText(views,"Выбранный год календаря",android.view.View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);assertEquals("Redundant bottom year switch must be removed",0,views.size());});
            }
            screenshot("calendar-12-large-text");navigate("Настройки");screenshot("settings-large-text");
        }
    }
    @Test public void monthAndYearPickerUsesLabeledNumericFieldsAndChecksLimits()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->{a.first=YearMonth.of(2026,10);a.scale=3;a.render();});
            onView(withContentDescription("Выбрать месяц и год")).perform(click());
            onView(withContentDescription("Номер месяца")).check(matches(isDisplayed())).check((v,error)->{if(error!=null)throw error;assertTrue(v instanceof android.widget.EditText);assertTrue("Month input must be outlined",v.getBackground() instanceof android.graphics.drawable.GradientDrawable);assertTrue(v.getHeight()>=context.getResources().getDisplayMetrics().density*48);});
            onView(withContentDescription("Год календаря")).check(matches(isDisplayed())).check((v,error)->{if(error!=null)throw error;assertTrue("Year input must be outlined",v.getBackground() instanceof android.graphics.drawable.GradientDrawable);assertTrue(v.getHeight()>=context.getResources().getDisplayMetrics().density*48);});
            screenshot("calendar-month-year-picker");
            onView(withContentDescription("Номер месяца")).perform(replaceText("13"));
            onView(withText("Открыть")).inRoot(isDialog()).perform(click());
            onView(withContentDescription("Номер месяца")).check((v,error)->{if(error!=null)throw error;assertNotNull("An invalid month must keep the dialog open with an error",((android.widget.EditText)v).getError());});
            onView(withContentDescription("Номер месяца")).perform(replaceText("11"));
            onView(withContentDescription("Год календаря")).perform(replaceText("2101"));
            onView(withText("Открыть")).inRoot(isDialog()).perform(click());
            onView(withContentDescription("Год календаря")).check((v,error)->{if(error!=null)throw error;assertNotNull("An out-of-range year must not be accepted",((android.widget.EditText)v).getError());});
            onView(withContentDescription("Год календаря")).perform(replaceText("2027"));
            onView(withText("Открыть")).inRoot(isDialog()).perform(click());
            activity.onActivity(a->{assertEquals(YearMonth.of(2027,11),a.first);assertEquals(3,a.scale);});
            onView(withText("12 мес.")).perform(click());onView(withContentDescription("Выбрать месяц и год")).perform(click());
            onView(withContentDescription("Номер месяца")).perform(replaceText("06"));onView(withContentDescription("Год календаря")).perform(replaceText("2100"));onView(withText("Открыть")).inRoot(isDialog()).perform(click());
            activity.onActivity(a->{assertEquals("Year overview always starts in January",YearMonth.of(2100,1),a.first);assertEquals(12,a.scale);});
        }
    }
    @Test public void lightEditorMatchesCardLayout()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){onView(withContentDescription("Добавить напоминание на сегодня")).perform(click());onView(withHint("Что нужно сделать?")).check(matches(isDisplayed()));onView(withContentDescription("Название *")).check((view,error)->{if(error!=null)throw error;assertTrue("Editor input needs a visible outlined surface",view.getBackground() instanceof android.graphics.drawable.GradientDrawable);assertTrue(view.getHeight()>=48*context.getResources().getDisplayMetrics().density);});onView(withContentDescription("Дата")).check(matches(isDisplayed()));onView(withContentDescription("Выбрать дату")).check(matches(isDisplayed()));onView(withText("Сохранить")).check(matches(isDisplayed()));screenshot("event-editor");}
    }
    @Test public void todayLegendAndAlarmToggleFitEveryTextSize()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            for(float size:new float[]{.85f,1f,1.15f}){
                activity.onActivity(a->{a.repo.textScale=size;a.scale=12;a.render();});InstrumentationRegistry.getInstrumentation().waitForIdleSync();android.os.SystemClock.sleep(200);
                activity.onActivity(a->{ArrayList<android.view.View> views=new ArrayList<>();a.root.findViewsWithText(views,"Сегодня",android.view.View.FIND_VIEWS_WITH_TEXT);assertEquals(1,views.size());android.widget.TextView today=(android.widget.TextView)views.get(0);assertEquals(1,today.getLineCount());assertNotNull(today.getLayout());assertEquals(0,today.getLayout().getEllipsisCount(0));assertTrue(today.getPaint().measureText("Сегодня")<=today.getWidth()-today.getPaddingLeft()-today.getPaddingRight());for(String label:new String[]{"Праздник","Выходной","Сокращённый","Напоминание"}){views.clear();a.root.findViewsWithText(views,label,android.view.View.FIND_VIEWS_WITH_TEXT);views.removeIf(v->!(v instanceof android.widget.TextView)||!((android.widget.TextView)v).getText().toString().equals(label));assertEquals(1,views.size());android.widget.TextView text=(android.widget.TextView)views.get(0);assertTrue(text.getTextSize()>=a.getResources().getDisplayMetrics().scaledDensity*10);assertEquals(1,text.getLineCount());assertTrue(text.getPaint().measureText(label)<=text.getWidth()-text.getPaddingLeft()-text.getPaddingRight());}});
            }
            screenshot("calendar-readable-large");onView(withContentDescription("Добавить напоминание на сегодня")).perform(click());onView(withContentDescription("Сигнал")).perform(scrollTo(),click());activity.onActivity(a->{assertTrue(a.editor.alarm.isChecked());android.view.View parent=(android.view.View)a.editor.alarm.getParent();assertTrue(a.editor.alarm.getRight()<=parent.getWidth());});screenshot("alarm-editor-large");
        }
    }
    @Test public void notificationChannelsContainExplicitSoundAndVibration()throws Exception{
        android.app.NotificationManager manager=(android.app.NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);Scheduler.channels(context);android.app.NotificationChannel sound=manager.getNotificationChannel(Scheduler.PUSH_CHANNEL),vibration=manager.getNotificationChannel(Scheduler.VIBRATION_CHANNEL),quiet=manager.getNotificationChannel("quiet");assertNotNull(sound.getSound());assertEquals(android.media.AudioAttributes.USAGE_NOTIFICATION,sound.getAudioAttributes().getUsage());assertTrue(sound.shouldVibrate());assertArrayEquals(new long[]{0,200,180,200},sound.getVibrationPattern());assertNull(vibration.getSound());assertTrue(vibration.shouldVibrate());assertNull(quiet.getSound());assertFalse(quiet.shouldVibrate());
        try(InputStream in=context.getResources().openRawResource(ru.dharma.calendar.R.raw.notification_chime)){byte[] signature=new byte[4];assertEquals(4,in.read(signature));assertEquals("RIFF",new String(signature,"US-ASCII"));}
        try(InputStream in=context.getResources().openRawResource(ru.dharma.calendar.R.raw.alarm_chime)){assertTrue(in.available()>10000);}
    }
    @Test public void alarmOutputDecodesFallbackAndStopsPlayback()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->{assertEquals(android.media.AudioAttributes.USAGE_ALARM,AlarmOutput.attributes().getUsage());android.media.MediaPlayer player=new android.media.MediaPlayer();try{player.setAudioAttributes(AlarmOutput.attributes());player.setDataSource(a,Scheduler.soundUri(a,"alarm_chime"));player.prepare();player.start();assertTrue(player.isPlaying());player.stop();assertFalse(player.isPlaying());}catch(Exception error){throw new AssertionError(error);}finally{player.release();}});
        }
    }
    @Test public void signalSettingsBackupMigrationAndInvalidImport()throws Exception{
        Repository repo=new Repository(context);repo.vibrationPattern=1;repo.signalSound="signal_soft";repo.signalVolume=37;repo.save();String backup=repo.backup();repo.vibrationPattern=0;repo.signalVolume=80;repo.restore(Repository.verifyBackup(backup),true);assertEquals(0,repo.vibrationPattern);assertEquals(80,repo.signalVolume);repo.restore(Repository.verifyBackup(backup),false);Repository loaded=new Repository(context);assertEquals(1,loaded.vibrationPattern);assertEquals(37,loaded.signalVolume);assertEquals("signal_soft",loaded.signalSound);
        JSONObject invalid=loaded.data().put("signalVolume",101);assertThrows(Exception.class,()->loaded.restore(invalid,false));assertEquals(37,new Repository(context).signalVolume);
        JSONObject old=loaded.data();old.remove("signalVolume");old.remove("signalSound");old.remove("vibrationPattern");loaded.restore(old,false);assertEquals(100,loaded.signalVolume);assertEquals(2,loaded.vibrationPattern);assertEquals("alarm_chime",loaded.signalSound);
    }
    @Test public void signalSettingsCanBeSelectedFromUi()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->{a.tab=2;a.render();a.soundSettings();});onView(withText("Вибрация уведомлений: Две коротких")).inRoot(isDialog()).perform(scrollTo(),click());onView(withText("Одна длинная")).inRoot(isDialog()).perform(click());assertEquals(1,new Repository(context).vibrationPattern);onView(withText("Вибрация уведомлений: Одна длинная")).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText("Звук напоминания: Звонок")).inRoot(isDialog()).perform(scrollTo(),click());onView(withText("Мягкий сигнал")).inRoot(isDialog()).perform(click());assertEquals("signal_soft",new Repository(context).signalSound);onView(withText("Звук напоминания: Мягкий сигнал")).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText("Громкость сигнала: 100%")).inRoot(isDialog()).perform(scrollTo(),click());onView(withContentDescription("Громкость сигнала")).perform(new androidx.test.espresso.ViewAction(){public org.hamcrest.Matcher<android.view.View> getConstraints(){return isAssignableFrom(android.widget.SeekBar.class);}public String getDescription(){return "set signal volume to 37 percent";}public void perform(androidx.test.espresso.UiController ui,android.view.View view){((android.widget.SeekBar)view).setProgress(37);ui.loopMainThreadUntilIdle();}});screenshot("signal-volume");onView(withText("Сохранить")).inRoot(isDialog()).perform(click());assertEquals(37,new Repository(context).signalVolume);onView(withText("Громкость сигнала: 37%")).inRoot(isDialog()).check(matches(isDisplayed()));screenshot("sound-settings-selected");
            onView(withText("Закрыть")).inRoot(isDialog()).perform(click());
        }
    }
    @Test public void everyVibrationOptionCreatesMatchingNotificationChannel(){
        android.app.NotificationManager manager=(android.app.NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        for(int n=0;n<3;n++){Repository repo=new Repository(context);repo.vibrationPattern=n;repo.save();Scheduler.channels(context);assertArrayEquals(VibrationPattern.timings(n),manager.getNotificationChannel("reminders-v7-"+n).getVibrationPattern());assertArrayEquals(VibrationPattern.timings(n),manager.getNotificationChannel("vibration-v6-"+n).getVibrationPattern());}
    }
    @Test public void stoppedSignalDoesNotReturnAfterBackgroundOrStaleOpen()throws Exception{
        InstrumentationRegistry.getInstrumentation().getUiAutomation().grantRuntimePermission(context.getPackageName(),android.Manifest.permission.POST_NOTIFICATIONS);
        String id,date;
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->{a.tab=2;a.render();});onView(withContentDescription("Проверка сигнала")).perform(scrollTo(),click());onView(withText("Выключить")).check(matches(isDisplayed()));android.os.SystemClock.sleep(500);
            String key=context.getSharedPreferences("alarm-active",0).getString("key","");assertFalse(key.isEmpty());id=key.substring(0,key.lastIndexOf('/'));date=key.substring(key.lastIndexOf('/')+1);
            android.app.NotificationManager manager=(android.app.NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);android.service.notification.StatusBarNotification notification=Arrays.stream(manager.getActiveNotifications()).filter(n->n.getId()==9||n.getId()==10).findFirst().orElseThrow(()->new AssertionError("Active signal notification must exist"));assertTrue((notification.getNotification().flags&android.app.Notification.FLAG_ONGOING_EVENT)!=0);assertFalse((notification.getNotification().flags&android.app.Notification.FLAG_AUTO_CANCEL)!=0);assertNotNull(notification.getNotification().contentIntent);assertNull(notification.getNotification().actions);
            shell("am start -W -a android.intent.action.MAIN -c android.intent.category.HOME");try(ActivityScenario<AlarmActivity> signal=ActivityScenario.launch(AlarmService.screenIntent(context,new Intent().putExtra("id",id).putExtra("date",date).putExtra("title","Тестовый сигнал")))){awaitWindowFocus(signal);onView(withText("Выключить")).perform(click());}InstrumentationRegistry.getInstrumentation().waitForIdleSync();assertTrue(Scheduler.stopped(context,id,LocalDate.parse(date)));assertEquals("",context.getSharedPreferences("alarm-active",0).getString("key",""));assertFalse(Arrays.stream(manager.getActiveNotifications()).anyMatch(n->n.getId()==9||n.getId()==10));
        }
        // Finish tracking the old main Activity before a real app relaunch. The
        // signal deliberately lives in a separate task excluded from Recents.
        context.startActivity(AlarmService.screenIntent(context,new Intent().putExtra("id",id).putExtra("date",date).putExtra("title","Устаревший сигнал")));InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        try(ActivityScenario<MainActivity> reopened=launchMain()){
            onView(withText("Выключить")).check(doesNotExist());onView(withText("Устаревший сигнал")).check(doesNotExist());
        }
    }
    @Test public void signalCloseFromNotificationAndExpiredScreenDoNotLeaveWindow()throws Exception{
        String id="test-closed",date=LocalDate.now().toString();
        try(ActivityScenario<MainActivity> main=launchMain();ActivityScenario<AlarmActivity> signal=ActivityScenario.launch(AlarmService.screenIntent(context,new Intent().putExtra("id",id).putExtra("date",date).putExtra("title","Сигнал для закрытия")))){
            awaitWindowFocus(signal);signal.moveToState(androidx.lifecycle.Lifecycle.State.CREATED);Scheduler.stop(context,id,LocalDate.now());
            // finishAndRemoveTask and lifecycle observation are asynchronous on Android 15.
            // Retain the strict DESTROYED assertion with a bounded deadline.
            long deadline=android.os.SystemClock.uptimeMillis()+10000;
            while(signal.getState()!=androidx.lifecycle.Lifecycle.State.DESTROYED&&android.os.SystemClock.uptimeMillis()<deadline){InstrumentationRegistry.getInstrumentation().waitForIdleSync();android.os.SystemClock.sleep(100);}
            assertTrue("The signal occurrence must be stopped",Scheduler.stopped(context,id,LocalDate.now()));
            assertEquals("The closed signal task must be destroyed",androidx.lifecycle.Lifecycle.State.DESTROYED,signal.getState());
        }
        try(ActivityScenario<MainActivity> main=launchMain()){
            context.startActivity(AlarmService.screenIntent(context,new Intent().putExtra("id","expired").putExtra("date",date).putExtra("expiresAt",System.currentTimeMillis()-1).putExtra("title","Истёкший сигнал")));InstrumentationRegistry.getInstrumentation().waitForIdleSync();onView(withText("Истёкший сигнал")).check(doesNotExist());
        }
    }
    @Test public void signalActivityShowsFullTextOverLockedScreen()throws Exception{
        String date=LocalDate.now().toString();
        try(ActivityScenario<MainActivity> main=launchMain()){
            try{shell("locksettings set-disabled false");shell("input keyevent KEYCODE_SLEEP");awaitKeyguard(true);
            try(ActivityScenario<AlarmActivity> signal=ActivityScenario.launch(AlarmService.screenIntent(context,new Intent().putExtra("id","locked-test").putExtra("date",date).putExtra("title","Полное название на экране блокировки").putExtra("description","Полное описание напоминания на заблокированном экране")))){
                awaitWindowFocus(signal);onView(withText("Полное название на экране блокировки")).check(matches(isDisplayed()));onView(withText("Полное описание напоминания на заблокированном экране")).check(matches(isDisplayed()));assertTrue(((android.os.PowerManager)context.getSystemService(Context.POWER_SERVICE)).isInteractive());screenshot("signal-lock-screen");onView(withText("Выключить")).perform(click());
            }
            }finally{unlockTestDisplay();}
        }
    }
    @Test public void calendarNavigationTargetsRemainAccessibleAtLargeText()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            String[] targets={"Открыть сегодняшний месяц","Предыдущий блок месяцев","Следующий блок месяцев","Выбрать месяц и год","Добавить напоминание на сегодня"};
            for(int mode:new int[]{1,3,6,12}){
                activity.onActivity(a->{a.repo.textScale=1.15f;a.first=YearMonth.of(2026,1);a.scale=mode;a.render();});
                for(String name:targets)onView(withContentDescription(name)).check((view,error)->{
                    if(error!=null)throw error;
                    float density=context.getResources().getDisplayMetrics().density;
                    assertTrue(name+" width at "+mode+" months",view.getWidth()+1>=48*density);
                    assertTrue(name+" height at "+mode+" months",view.getHeight()+1>=48*density);
                });
                onView(withText(mode+" мес.")).check(matches(isDisplayed()));
                screenshot("calendar-navigation-"+mode+"-large-text");
            }
        }
    }
    @Test public void bottomNavigationAndCalendarCellsFit()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            onView(withContentDescription("Раздел: Календарь")).check(matches(isDisplayed()));navigate("Напоминания");onView(withHint("Название, описание или дата")).check(matches(isDisplayed()));navigate("Настройки");onView(withContentDescription("Звук и вибрация")).check(matches(isDisplayed()));navigate("Календарь");onView(withContentDescription("Раздел: Напоминания")).check(matches(isDisplayed()));onView(withContentDescription("Раздел: Настройки")).check(matches(isDisplayed()));
            for(int scale:new int[]{1,3}){
                activity.onActivity(a->{a.scale=scale;a.first=YearMonth.of(2026,10);a.render();});InstrumentationRegistry.getInstrumentation().waitForIdleSync();android.os.SystemClock.sleep(150);
                activity.onActivity(a->{CalendarGrid grid=(CalendarGrid)a.body.findViewWithTag("calendar-grid");assertNotNull(grid);assertTrue(grid.hits.size()>=31);CalendarGrid.Hit hit=grid.hits.stream().filter(h->LocalDate.of(2026,10,12).equals(h.date)).findFirst().get();float ratio=hit.rect.height()/hit.rect.width();if(scale==1)assertTrue("Single-month cells need a little more height",ratio>=1f&&ratio<=1.15f);else {assertTrue("Three-month cells must not be squashed",hit.rect.height()>=a.dp(32));android.widget.ScrollView stack=(android.widget.ScrollView)a.body.findViewWithTag("calendar-three-month-scroll");assertNotNull(stack);assertTrue("Three months must scroll to retain legible days",grid.getHeight()>stack.getHeight());}});screenshot(scale==1?"calendar-1-roomy":"calendar-3-roomy");
            }
        }
    }
    @Test public void singleMonthHasRoomAndCenteredArrowsAtEveryTextSize()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            for(float size:new float[]{.85f,1f,1.15f})for(YearMonth month:new YearMonth[]{YearMonth.of(2027,2),YearMonth.of(2026,10),YearMonth.of(2026,3)}){
                activity.onActivity(a->{a.repo.textScale=size;a.scale=1;a.first=month;a.render();});InstrumentationRegistry.getInstrumentation().waitForIdleSync();android.os.SystemClock.sleep(150);
                activity.onActivity(a->{
                    CalendarGrid grid=null;for(int n=0;n<a.body.getChildCount();n++)if(a.body.getChildAt(n) instanceof CalendarGrid)grid=(CalendarGrid)a.body.getChildAt(n);assertNotNull(grid);assertEquals(month.lengthOfMonth(),grid.hits.size());
                    for(CalendarGrid.Hit hit:grid.hits){assertTrue("Dates must fit inside the calendar",hit.rect.top>=0&&hit.rect.bottom<=grid.getHeight());assertTrue("Dates must retain usable height",hit.rect.height()>=a.dp(32));assertTrue("Dates must not become too tall",hit.rect.height()/hit.rect.width()<=1.15f);}
                    CalendarGrid.Hit first=grid.hits.get(0),last=grid.hits.get(grid.hits.size()-1);assertEquals("Single month must start at the top",grid.dp(30),first.rect.top,grid.dp(1));
                    for(String label:new String[]{"Предыдущий блок месяцев","Следующий блок месяцев"}){
                        ArrayList<android.view.View> views=new ArrayList<>();a.root.findViewsWithText(views,label,android.view.View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);assertEquals(1,views.size());assertTrue("Arrows must use centered icons",views.get(0) instanceof android.widget.ImageButton);android.widget.ImageButton arrow=(android.widget.ImageButton)views.get(0);assertEquals(android.widget.ImageView.ScaleType.CENTER,arrow.getScaleType());android.graphics.RectF icon=new android.graphics.RectF(arrow.getDrawable().getBounds());arrow.getImageMatrix().mapRect(icon);assertEquals(arrow.getWidth()/2f,icon.centerX()+arrow.getPaddingLeft(),a.dp(1));assertEquals(arrow.getHeight()/2f,icon.centerY()+arrow.getPaddingTop(),a.dp(1));
                    }
                });if(size==1f)screenshot("calendar-roomy-"+month);
            }
            activity.onActivity(a->{a.first=YearMonth.of(2026,1);a.scale=12;a.render();});onView(withContentDescription("Следующий блок месяцев")).perform(click());activity.onActivity(a->{assertEquals(2027,a.first.getYear());assertEquals(12,a.scale);});onView(withContentDescription("Предыдущий блок месяцев")).perform(click());activity.onActivity(a->assertEquals(2026,a.first.getYear()));
        }
    }
    @Test public void classicCalendarAndBlueControls() throws Exception {
        try(ActivityScenario<MainActivity> activity=launchMain()){
            onView(withText("1 мес.")).check(matches(androidx.test.espresso.matcher.ViewMatchers.isSelected()));
            onView(withText("1 мес.")).check((v,error)->{
                if(error!=null)throw error;
                assertEquals(0xFF216BD4,((android.widget.TextView)v).getCurrentTextColor());
            });
            screenshot("classic-blue-calendar");
            onView(withText("3 мес.")).perform(click());
            onView(withText("3 мес.")).check(matches(androidx.test.espresso.matcher.ViewMatchers.isSelected()));
            navigate("Настройки");
            activity.onActivity(a->{
                android.widget.LinearLayout list=(android.widget.LinearLayout)((android.widget.ScrollView)a.body.getChildAt(0)).getChildAt(0);
                int count=0;
                for(int i=0;i<list.getChildCount();i++){
                    if(!(list.getChildAt(i) instanceof android.widget.LinearLayout))continue;
                    android.widget.LinearLayout row=(android.widget.LinearLayout)list.getChildAt(i);
                    assertTrue(row.isClickable() && row.isFocusable());
                    assertTrue(row.getBackground() instanceof android.graphics.drawable.RippleDrawable);
                    assertNotNull(((android.widget.ImageView)row.getChildAt(0)).getDrawable());
                    assertTrue(row.getHeight()>=a.dp(48));
                    count++;
                }
                assertEquals(9,count);
            });
            screenshot("classic-blue-settings");
        }
    }

    @Test public void bottomNavigationHasTouchTargetsAndSettingsGroups()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            for(float size:new float[]{.85f,1f,1.15f}){
                activity.onActivity(a->{a.repo.textScale=size;a.render();});InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                activity.onActivity(a->{android.widget.LinearLayout header=(android.widget.LinearLayout)a.root.getChildAt(0);assertEquals("DHARMA",header.getChildAt(0).getContentDescription());assertEquals(0,((android.widget.LinearLayout.LayoutParams)header.getLayoutParams()).leftMargin);android.widget.LinearLayout panel=(android.widget.LinearLayout)a.root.getChildAt(a.root.getChildCount()-1);android.widget.LinearLayout items=(android.widget.LinearLayout)panel.getChildAt(0);assertEquals(3,items.getChildCount());String[] sections={"Календарь","Напоминания","Настройки"};for(int n=0;n<3;n++){android.view.View item=items.getChildAt(n);assertEquals("Раздел: "+sections[n],item.getContentDescription());assertTrue(item.getHeight()>=a.dp(48));assertTrue(item.getWidth()>=a.dp(48));assertEquals(n==a.tab,item.isSelected());}});
            }
            navigate("Настройки");
            activity.onActivity(a->{android.widget.LinearLayout list=(android.widget.LinearLayout)((android.widget.ScrollView)a.body.getChildAt(0)).getChildAt(0);String[] expected={"Группа настроек: Календарь и внешний вид","Производственный календарь","Размер текста","Группа настроек: Уведомления и сигналы","Звук и вибрация","Разрешения Android / Xiaomi","Проверка PUSH-уведомлений","Проверка сигнала","Группа настроек: Данные","Резервное копирование","Группа настроек: Приложение","Обновление приложения","О приложении"};assertEquals(expected.length,list.getChildCount());for(int n=0;n<expected.length;n++)assertEquals(expected[n],list.getChildAt(n).getContentDescription());});screenshot("settings-grouped");
        }
    }
    @Test public void manualDateAndTimeRejectExtraDigitsAndInvalidParts()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            onView(withContentDescription("Добавить напоминание на сегодня")).perform(click());onView(withHint("Что нужно сделать?")).perform(replaceText("Границы ввода"),closeSoftKeyboard());
            onView(withContentDescription("Время")).perform(replaceText(""),typeText("2359"),closeSoftKeyboard());
            onView(withContentDescription("Дата")).perform(replaceText(""),typeText("29022028"),closeSoftKeyboard());
            activity.onActivity(a->{
                assertEquals("23:59",a.editor.time.getText().toString());assertEquals("29.02.2028",a.editor.date.getText().toString());
                a.editor.time.getText().replace(0,2,"24");a.editor.time.getText().replace(3,5,"60");a.editor.time.getText().append("9");assertEquals("23:59",a.editor.time.getText().toString());
                a.editor.date.getText().replace(0,2,"30");a.editor.date.getText().replace(3,5,"13");a.editor.date.getText().replace(6,10,"2101");a.editor.date.getText().append("9");assertEquals("29.02.2028",a.editor.date.getText().toString());
                a.editor.date.getText().replace(0,10,"31.04.2028");assertEquals("29.02.2028",a.editor.date.getText().toString());
                a.editor.time.getText().replace(0,2,"7");((BoundedDateTimeEditText)a.editor.time).normalize();assertEquals("07:59",a.editor.time.getText().toString());
                a.editor.date.getText().replace(0,2,"9");((BoundedDateTimeEditText)a.editor.date).normalize();assertEquals("09.02.2028",a.editor.date.getText().toString());
                a.editor.repeat.setSelection(Event.Repeat.YEARLY.ordinal());a.editor.limited.setChecked(true);a.editor.end.setText("31.12.2100");a.editor.end.getText().replace(6,10,"2101");a.editor.end.getText().append("0");assertEquals("31.12.2100",a.editor.end.getText().toString());
            });screenshot("editor-bounded-date-time");onView(withText("Сохранить")).perform(click());Event saved=new Repository(context).events.get(0);assertEquals(LocalTime.of(7,59),saved.time);assertEquals(LocalDate.of(2028,2,9),saved.start);assertEquals(LocalDate.of(2100,12,31),saved.until);
        }
    }
    @Test public void timeEntryAdvancesToMinutesAndPadsHoursOnManualTransition()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            onView(withContentDescription("Добавить напоминание на сегодня")).perform(click());
            onView(withHint("Что нужно сделать?")).perform(replaceText("Переход к минутам"),closeSoftKeyboard());
            onView(withContentDescription("Время")).perform(replaceText(""),typeText("23"));
            activity.onActivity(a->{assertEquals("23:",a.editor.time.getText().toString());assertEquals(3,a.editor.time.getSelectionStart());});
            onView(withContentDescription("Время")).perform(typeText("59"),closeSoftKeyboard());
            activity.onActivity(a->{a.editor.time.setSelection(0,2);});
            onView(withContentDescription("Время")).perform(androidx.test.espresso.action.ViewActions.typeTextIntoFocusedView("12"));
            activity.onActivity(a->{assertEquals("12:59",a.editor.time.getText().toString());assertEquals(3,a.editor.time.getSelectionStart());assertEquals(5,a.editor.time.getSelectionEnd());});
            onView(withContentDescription("Время")).perform(androidx.test.espresso.action.ViewActions.typeTextIntoFocusedView("34"),closeSoftKeyboard());
            activity.onActivity(a->{assertEquals("12:34",a.editor.time.getText().toString());a.editor.time.setSelection(0,2);});
            onView(withContentDescription("Время")).perform(androidx.test.espresso.action.ViewActions.typeTextIntoFocusedView("9"),closeSoftKeyboard());
            activity.onActivity(a->{
                assertEquals("9:34",a.editor.time.getText().toString());a.editor.time.setSelection(2,4);
                assertEquals("09:34",a.editor.time.getText().toString());assertEquals(3,a.editor.time.getSelectionStart());assertEquals(5,a.editor.time.getSelectionEnd());
                for(int hour=0;hour<10;hour++){
                    a.editor.time.setSelection(0,2);a.editor.time.getText().replace(0,2,String.valueOf(hour));a.editor.time.setSelection(2,4);
                    assertEquals("0"+hour+":34",a.editor.time.getText().toString());
                }
                a.editor.time.setText("9:");a.editor.time.setSelection(2);assertEquals("09:",a.editor.time.getText().toString());assertEquals(3,a.editor.time.getSelectionStart());
                a.editor.time.setText("09:34");a.editor.time.setSelection(0,2);a.editor.time.getText().replace(0,2,"24");assertEquals("09:34",a.editor.time.getText().toString());
                a.editor.time.setSelection(3,5);a.editor.time.getText().replace(3,5,"60");assertEquals("09:34",a.editor.time.getText().toString());
            });
            screenshot("editor-time-auto-minutes");onView(withText("Сохранить")).perform(click());assertEquals(LocalTime.of(9,34),new Repository(context).events.get(0).time);
        }
    }
    @Test public void bundledPushToneIsPublicReadOnlyAndChannelChoicesStayIntact()throws Exception{
        android.net.Uri uri=Scheduler.notificationSound(context);assertEquals("content",uri.getScheme());assertEquals("audio/wav",context.getContentResolver().getType(uri));
        try(InputStream in=context.getContentResolver().openInputStream(uri)){byte[] signature=new byte[4];assertEquals(4,in.read(signature));assertEquals("RIFF",new String(signature,"US-ASCII"));}
        try{context.getContentResolver().openFileDescriptor(uri,"w");fail("Notification tone must be read only");}catch(FileNotFoundException expected){}
        try{context.getContentResolver().openInputStream(uri.buildUpon().path("/calendar-v1.json").build());fail("Provider must not expose app data");}catch(FileNotFoundException expected){}
        android.app.NotificationManager manager=(android.app.NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);Scheduler.channels(context);assertEquals(uri,manager.getNotificationChannel(Scheduler.PUSH_CHANNEL).getSound());
        String mutedId="test-muted-"+UUID.randomUUID(),blockedId="test-blocked-"+UUID.randomUUID();
        android.app.NotificationChannel muted=new android.app.NotificationChannel(mutedId,"Выключенный звук",android.app.NotificationManager.IMPORTANCE_LOW);muted.setSound(null,null);manager.createNotificationChannel(muted);
        try{
            Scheduler.createPushChannel(context,manager,mutedId,null,VibrationPattern.timings(2));assertNull("Existing system sound choice must remain off",manager.getNotificationChannel(mutedId).getSound());assertEquals(android.app.NotificationManager.IMPORTANCE_LOW,manager.getNotificationChannel(mutedId).getImportance());
            android.app.NotificationChannel blocked=new android.app.NotificationChannel("old-blocked","Запрещён",android.app.NotificationManager.IMPORTANCE_NONE);Scheduler.createPushChannel(context,manager,blockedId,blocked,VibrationPattern.timings(2));assertEquals("Migration must retain a blocked channel",android.app.NotificationManager.IMPORTANCE_NONE,manager.getNotificationChannel(blockedId).getImportance());
        }finally{manager.deleteNotificationChannel(mutedId);manager.deleteNotificationChannel(blockedId);}
    }
    @Test public void signalNotificationRemainsStableAcrossRefreshAndDuplicateStart()throws Exception{
        String id="test-stable-signal",date=LocalDate.now().toString();InstrumentationRegistry.getInstrumentation().getUiAutomation().grantRuntimePermission(context.getPackageName(),android.Manifest.permission.POST_NOTIFICATIONS);
        try(ActivityScenario<MainActivity> main=launchMain()){
            Intent signal=new Intent(context,AlarmService.class).putExtra("id",id).putExtra("date",date).putExtra("title","Стабильный сигнал");
            main.onActivity(a->a.startForegroundService(signal));android.os.SystemClock.sleep(500);
            android.app.NotificationManager manager=(android.app.NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
            try{
                // Wait for the text notification before checking stable identity.
                // Sound preparation must not replace it with a media card.
                android.service.notification.StatusBarNotification original=null;long readyDeadline=android.os.SystemClock.uptimeMillis()+5000;
                do{original=Arrays.stream(manager.getActiveNotifications()).filter(n->n.getId()==AlarmService.NOTICE_ID&&(n.getNotification().flags&android.app.Notification.FLAG_ONLY_ALERT_ONCE)!=0&&"android.app.Notification$BigTextStyle".equals(n.getNotification().extras.getString(android.app.Notification.EXTRA_TEMPLATE))).findFirst().orElse(null);if(original!=null)break;android.os.SystemClock.sleep(50);}while(android.os.SystemClock.uptimeMillis()<readyDeadline);
                assertNotNull("Signal must publish its text notification",original);long expires=context.getSharedPreferences("alarm-active",0).getLong("expiresAt",0);
                main.onActivity(a->a.startForegroundService(signal));InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                long deadline=android.os.SystemClock.uptimeMillis()+6500;
                do{android.service.notification.StatusBarNotification[] active=manager.getActiveNotifications();assertEquals("One stable signal notification must remain",1,active.length);assertEquals(original.getKey(),active[0].getKey());assertEquals("Notification must not be reposted every two seconds",original.getPostTime(),active[0].getPostTime());assertTrue((active[0].getNotification().flags&android.app.Notification.FLAG_ONGOING_EVENT)!=0);assertEquals("Duplicate delivery must not restart the minute",expires,context.getSharedPreferences("alarm-active",0).getLong("expiresAt",0));android.os.SystemClock.sleep(50);}while(android.os.SystemClock.uptimeMillis()<deadline);
                screenshot("signal-stable-screen");
            }finally{Scheduler.stop(context,id,LocalDate.now());awaitSignalStopped();}
            assertFalse(Arrays.stream(manager.getActiveNotifications()).anyMatch(n->n.getId()==AlarmService.NOTICE_ID));
        }
    }
    @Test public void normalPushUsesStableBundledToneRatherThanOldSilentChannel()throws Exception{
        InstrumentationRegistry.getInstrumentation().getUiAutomation().grantRuntimePermission(context.getPackageName(),android.Manifest.permission.POST_NOTIFICATIONS);
        android.app.NotificationManager manager=(android.app.NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        android.app.NotificationChannel old=new android.app.NotificationChannel("reminders-v2","Старый тихий канал",android.app.NotificationManager.IMPORTANCE_NONE);old.setSound(null,null);old.enableVibration(false);manager.createNotificationChannel(old);Scheduler.channels(context);
        assertEquals(Scheduler.PUSH_CHANNEL,Scheduler.pushChannel(SignalPolicy.Mode.SOUND_AND_VIBRATION,2));assertEquals(Scheduler.VIBRATION_CHANNEL,Scheduler.pushChannel(SignalPolicy.Mode.VIBRATION,2));assertEquals("quiet",Scheduler.pushChannel(SignalPolicy.Mode.QUIET,2));
        Event event=new Event();event.title="Проверка звука PUSH";Scheduler.push(context,event,LocalDate.now(),false);android.app.Notification delivered=null;long postedDeadline=android.os.SystemClock.uptimeMillis()+5000;do{android.service.notification.StatusBarNotification posted=Arrays.stream(manager.getActiveNotifications()).filter(n->Scheduler.key(event.id,LocalDate.now()).equals(n.getTag())).findFirst().orElse(null);if(posted!=null){delivered=posted.getNotification();break;}android.os.SystemClock.sleep(20);}while(android.os.SystemClock.uptimeMillis()<postedDeadline);assertNotNull("PUSH must be posted",delivered);assertEquals(Scheduler.PUSH_CHANNEL,delivered.getChannelId());android.app.NotificationChannel channel=manager.getNotificationChannel(Scheduler.PUSH_CHANNEL);assertTrue(channel.getImportance()>=android.app.NotificationManager.IMPORTANCE_DEFAULT);assertTrue(channel.shouldVibrate());assertEquals(Scheduler.notificationSound(context),channel.getSound());
        android.media.Ringtone tone=android.media.RingtoneManager.getRingtone(context,channel.getSound());assertNotNull(tone);try{tone.setAudioAttributes(Scheduler.notificationAttributes());tone.play();boolean started=false;long deadline=android.os.SystemClock.uptimeMillis()+500;do{started=tone.isPlaying();if(started)break;android.os.SystemClock.sleep(10);}while(android.os.SystemClock.uptimeMillis()<deadline);assertTrue("System notification tone must actually start",started);}finally{tone.stop();manager.cancel(Scheduler.key(event.id,LocalDate.now()),1);}
    }
    @Test public void dismissedSignalStopsOutputAndAppAlwaysOffersSignalControls()throws Exception{
        String id="test-dismiss-signal",date=LocalDate.now().toString();InstrumentationRegistry.getInstrumentation().getUiAutomation().grantRuntimePermission(context.getPackageName(),android.Manifest.permission.POST_NOTIFICATIONS);
        try(ActivityScenario<MainActivity> main=launchMain()){
            main.onActivity(a->a.startForegroundService(new Intent(a,AlarmService.class).putExtra("id",id).putExtra("date",date).putExtra("title","Доступный сигнал").putExtra("description","Полное описание")));
            android.os.SystemClock.sleep(500);main.onActivity(MainActivity::render);onView(withContentDescription("Выключить активный сигнал")).check(matches(isDisplayed()));assertNotNull(AlarmService.activeIntent(context));
            android.app.NotificationManager manager=(android.app.NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);android.app.Notification notification=Arrays.stream(manager.getActiveNotifications()).filter(n->n.getId()==9||n.getId()==10).findFirst().orElseThrow(()->new AssertionError("Signal notification must exist")).getNotification();assertNotNull(notification.deleteIntent);assertTrue((notification.flags&android.app.Notification.FLAG_NO_CLEAR)!=0);assertNull(notification.extras.getParcelable(android.app.Notification.EXTRA_MEDIA_SESSION));assertEquals("android.app.Notification$BigTextStyle",notification.extras.getString(android.app.Notification.EXTRA_TEMPLATE));assertEquals("Доступный сигнал",notification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString());assertEquals("Напоминание",notification.extras.getCharSequence(android.app.Notification.EXTRA_SUB_TEXT).toString());assertEquals(R.drawable.ic_notification_reminder,notification.getSmallIcon().getResId());assertEquals("Напоминание",manager.getNotificationChannel("alarms").getName().toString());assertEquals("Полное описание",notification.extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT).toString());
            notification.deleteIntent.send();awaitSignalStopped();assertNull(AlarmService.activeIntent(context));assertTrue(Scheduler.stopped(context,id,LocalDate.now()));assertFalse(context.getSharedPreferences("alarm-output",0).getBoolean("soundStarted",true));assertFalse(Arrays.stream(manager.getActiveNotifications()).anyMatch(n->n.getId()==9||n.getId()==10));
        }
    }
    @Test public void textSignalSwipeNeverLeavesSoundWithoutControls()throws Exception{
        String id="test-text-swipe",date=LocalDate.now().toString(),title="Название сигнала",description="Описание события в обычной карточке";InstrumentationRegistry.getInstrumentation().getUiAutomation().grantRuntimePermission(context.getPackageName(),android.Manifest.permission.POST_NOTIFICATIONS);
        try(ActivityScenario<MainActivity> main=launchMain()){
            main.onActivity(a->a.startForegroundService(new Intent(a,AlarmService.class).putExtra("id",id).putExtra("date",date).putExtra("title",title).putExtra("description",description)));
            android.app.NotificationManager manager=(android.app.NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
            try{long ready=android.os.SystemClock.uptimeMillis()+10000;while((!context.getSharedPreferences("alarm-output",0).getBoolean("soundStarted",false)||!(id+"/"+date).equals(context.getSharedPreferences("alarm-active",0).getString("key","")))&&android.os.SystemClock.uptimeMillis()<ready)android.os.SystemClock.sleep(50);assertTrue("Default signal melody must actually start: "+context.getSharedPreferences("alarm-output",0).getAll(),context.getSharedPreferences("alarm-output",0).getBoolean("soundStarted",false));shell("cmd statusbar collapse");int width=context.getResources().getDisplayMetrics().widthPixels,height=context.getResources().getDisplayMetrics().heightPixels;shell("cmd statusbar expand-notifications");screenshot("signal-text-shade-before-assert");android.graphics.Rect bounds=notificationBounds(title);assertFalse(notificationBounds(description).isEmpty());screenshot("signal-text-notification");shell("input swipe "+(width-45)+" "+bounds.centerY()+" 30 "+bounds.centerY()+" 450");android.os.SystemClock.sleep(1000);
                boolean remains=Arrays.stream(manager.getActiveNotifications()).anyMatch(n->n.getId()==AlarmService.NOTICE_ID);
                if(remains){assertNotNull(AlarmService.activeIntent(context));shell("cmd statusbar collapse");main.onActivity(MainActivity::render);onView(withContentDescription("Выключить активный сигнал")).check(matches(isDisplayed()));}
                else{awaitSignalStopped();assertNull("Dismissed card must stop the active signal",AlarmService.activeIntent(context));assertTrue(Scheduler.stopped(context,id,LocalDate.now()));assertFalse(context.getSharedPreferences("alarm-output",0).getBoolean("soundStarted",true));assertFalse(context.getSharedPreferences("alarm-output",0).getBoolean("vibrationRequested",true));}
            }finally{shell("cmd statusbar collapse");Scheduler.stop(context,id,LocalDate.now());awaitSignalStopped();}
        }
    }
    private android.graphics.Rect notificationBounds(String title){
        long deadline=android.os.SystemClock.uptimeMillis()+10000;android.app.UiAutomation automation=InstrumentationRegistry.getInstrumentation().getUiAutomation();StringBuilder diagnostic=new StringBuilder();
        while(android.os.SystemClock.uptimeMillis()<deadline){List<android.view.accessibility.AccessibilityNodeInfo> roots=new ArrayList<>();android.view.accessibility.AccessibilityNodeInfo active=automation.getRootInActiveWindow();if(active!=null)roots.add(active);for(android.view.accessibility.AccessibilityWindowInfo window:automation.getWindows()){android.view.accessibility.AccessibilityNodeInfo root=window.getRoot();if(root!=null)roots.add(root);}diagnostic.setLength(0);
            for(android.view.accessibility.AccessibilityNodeInfo root:roots){ArrayDeque<android.view.accessibility.AccessibilityNodeInfo> nodes=new ArrayDeque<>();nodes.add(root);int scanned=0;while(!nodes.isEmpty()&&scanned++<500){android.view.accessibility.AccessibilityNodeInfo node=nodes.removeFirst();String text=String.valueOf(node.getText()),description=String.valueOf(node.getContentDescription());android.graphics.Rect rect=new android.graphics.Rect();node.getBoundsInScreen(rect);if(diagnostic.length()<8000&&(!"null".equals(text)||!"null".equals(description)))diagnostic.append(node.getPackageName()).append(':').append(text).append('/').append(description).append(" visible=").append(node.isVisibleToUser()).append(' ').append(rect).append('\n');if((text.contains(title)||description.contains(title))&&node.isVisibleToUser()&&!rect.isEmpty()&&rect.centerX()>0&&rect.centerX()<context.getResources().getDisplayMetrics().widthPixels)return rect;for(int child=0;child<node.getChildCount();child++){android.view.accessibility.AccessibilityNodeInfo next=node.getChild(child);if(next!=null)nodes.addLast(next);}}}
            android.os.SystemClock.sleep(100);
        }throw new AssertionError("Text must be visible in notification shade: "+title+"\n"+diagnostic);
    }
    @Test public void upgradeRepairsMutedPushDefaultsWithoutManualReset()throws Exception{
        android.app.NotificationManager manager=(android.app.NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        Repository repo=new Repository(context);repo.pushChannelRevision=100000+(int)(android.os.SystemClock.uptimeMillis()%100000);repo.save();String oldId="reminders-v6-2-r"+repo.pushChannelRevision;
        android.app.NotificationChannel legacy=new android.app.NotificationChannel(oldId,"Старые тихие настройки",android.app.NotificationManager.IMPORTANCE_LOW);legacy.setSound(null,null);legacy.enableVibration(false);manager.createNotificationChannel(legacy);
        try{Scheduler.channels(context);String repairedId=Scheduler.pushChannel(SignalPolicy.Mode.SOUND_AND_VIBRATION,repo);assertNotEquals(oldId,repairedId);android.app.NotificationChannel repaired=manager.getNotificationChannel(repairedId);assertEquals(android.app.NotificationManager.IMPORTANCE_HIGH,repaired.getImportance());assertEquals(Scheduler.notificationSound(context),repaired.getSound());assertTrue(repaired.shouldVibrate());assertArrayEquals(VibrationPattern.timings(2),repaired.getVibrationPattern());assertEquals("alarm_chime",new Repository(context).signalSound);assertEquals(100,new Repository(context).signalVolume);
            Scheduler.channels(context);assertEquals(repairedId,Scheduler.pushChannel(SignalPolicy.Mode.SOUND_AND_VIBRATION,new Repository(context)));assertEquals(Scheduler.notificationSound(context),manager.getNotificationChannel(repairedId).getSound());
            InstrumentationRegistry.getInstrumentation().getUiAutomation().grantRuntimePermission(context.getPackageName(),android.Manifest.permission.POST_NOTIFICATIONS);Event event=new Event();event.title="PUSH после обновления";try{Scheduler.push(context,event,LocalDate.now(),false);android.service.notification.StatusBarNotification posted=null;long deadline=android.os.SystemClock.uptimeMillis()+5000;do{posted=Arrays.stream(manager.getActiveNotifications()).filter(n->Scheduler.key(event.id,LocalDate.now()).equals(n.getTag())).findFirst().orElse(null);if(posted!=null)break;android.os.SystemClock.sleep(20);}while(android.os.SystemClock.uptimeMillis()<deadline);assertNotNull(posted);assertEquals(repairedId,posted.getNotification().getChannelId());}finally{manager.cancel(Scheduler.key(event.id,LocalDate.now()),1);}
        }finally{manager.deleteNotificationChannel(oldId);manager.deleteNotificationChannel(Scheduler.pushChannel(SignalPolicy.Mode.SOUND_AND_VIBRATION,repo));manager.deleteNotificationChannel(Scheduler.pushChannel(SignalPolicy.Mode.VIBRATION,repo));}
    }
    @Test public void pushShowsTitleAndFullDescriptionForMainAndEarly()throws Exception{
        InstrumentationRegistry.getInstrumentation().getUiAutomation().grantRuntimePermission(context.getPackageName(),android.Manifest.permission.POST_NOTIFICATIONS);
        android.app.NotificationManager manager=(android.app.NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        Event event=new Event();event.title="Название напоминания";event.description="Длинное описание события. ".repeat(15);event.validate();
        for(boolean early:new boolean[]{false,true}){
            Scheduler.push(context,event,LocalDate.now(),early);android.app.Notification posted=null;long deadline=android.os.SystemClock.uptimeMillis()+5000;
            do{android.service.notification.StatusBarNotification found=Arrays.stream(manager.getActiveNotifications()).filter(n->Scheduler.key(event.id,LocalDate.now()).equals(n.getTag())).findFirst().orElse(null);if(found!=null&&("Напоминание").equals(found.getNotification().extras.getCharSequence(android.app.Notification.EXTRA_SUB_TEXT,"" ).toString())){posted=found.getNotification();break;}android.os.SystemClock.sleep(20);}while(android.os.SystemClock.uptimeMillis()<deadline);
            assertNotNull("PUSH should be posted with its reminder type; active="+Arrays.toString(manager.getActiveNotifications()),posted);assertEquals(event.title,posted.extras.getCharSequence(android.app.Notification.EXTRA_TITLE,"" ).toString());assertEquals(event.description,posted.extras.getCharSequence(android.app.Notification.EXTRA_TEXT,"" ).toString());assertEquals(event.description,posted.extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT,"" ).toString());manager.cancel(Scheduler.key(event.id,LocalDate.now()),1);
        }
    }
    @Test public void resetDefaultsRestoresSoundEvenWhenCurrentChannelIsMuted()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->{
                a.repo.pushSound=android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION).toString();a.repo.pushChannelRevision=a.nextPushRevision();a.repo.signalSound="signal_soft";a.repo.signalVolume=0;a.repo.vibrationPattern=1;a.repo.save();
                android.app.NotificationManager manager=(android.app.NotificationManager)a.getSystemService(Context.NOTIFICATION_SERVICE);String oldId=Scheduler.pushChannel(SignalPolicy.Mode.SOUND_AND_VIBRATION,a.repo);
                android.app.NotificationChannel muted=new android.app.NotificationChannel(oldId,"Тихий профиль",android.app.NotificationManager.IMPORTANCE_HIGH);muted.setSound(null,null);muted.enableVibration(false);manager.createNotificationChannel(muted);a.tab=2;a.render();a.soundSettings();
            });
            onView(withText("Мелодия PUSH: Без звука")).inRoot(isDialog()).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withText("Восстановить стандартные настройки")).inRoot(isDialog()).perform(scrollTo(),click());
            Repository restored=new Repository(context);assertEquals("notification_chime",restored.pushSound);assertEquals("alarm_chime",restored.signalSound);assertEquals(100,restored.signalVolume);assertEquals(2,restored.vibrationPattern);
            android.app.NotificationChannel channel=((android.app.NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE)).getNotificationChannel(Scheduler.pushChannel(SignalPolicy.Mode.SOUND_AND_VIBRATION,restored));assertEquals(Scheduler.notificationSound(context),channel.getSound());assertTrue(channel.shouldVibrate());assertArrayEquals(VibrationPattern.timings(2),channel.getVibrationPattern());
            onView(withText("Мелодия PUSH: Короткий звонок")).inRoot(isDialog()).perform(scrollTo()).check(matches(isDisplayed()));screenshot("sound-settings-defaults");onView(withText("Закрыть")).inRoot(isDialog()).perform(click());
            activity.onActivity(a->a.soundSettings());onView(withText("Звук напоминания: Звонок")).inRoot(isDialog()).perform(scrollTo()).check(matches(isDisplayed()));onView(withText("Закрыть")).inRoot(isDialog()).perform(click());
        }
    }
    @Test public void pushToneSelectionUsesNewChannelAndBackupPreservesIt()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->{a.repo.pushSound=android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION).toString();a.repo.pushChannelRevision=a.nextPushRevision();a.repo.save();a.tab=2;a.render();a.soundSettings();a.chooseTone(true);});
            androidx.test.espresso.Espresso.onData(org.hamcrest.Matchers.equalTo("Короткий звонок")).inRoot(isDialog()).perform(click());Repository selected=new Repository(context);assertEquals("notification_chime",selected.pushSound);assertTrue(selected.pushChannelRevision>1);
            onView(withText("Мелодия PUSH: Короткий звонок")).inRoot(isDialog()).perform(scrollTo()).check(matches(isDisplayed()));onView(withText("Закрыть")).inRoot(isDialog()).perform(click());
            String backup=selected.backup();selected.pushSound=android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION).toString();selected.save();selected.restore(Repository.verifyBackup(backup),false);assertEquals("notification_chime",new Repository(context).pushSound);assertEquals(selected.pushChannelRevision,new Repository(context).pushChannelRevision);
            JSONObject invalid=selected.data();invalid.put("pushSound","file:///invalid");assertThrows(Exception.class,()->selected.restore(invalid,false));assertEquals("notification_chime",new Repository(context).pushSound);
            JSONObject old=selected.data();old.remove("pushSound");old.remove("pushChannelRevision");selected.restore(old,false);assertEquals("notification_chime",selected.pushSound);assertEquals(0,selected.pushChannelRevision);
        }
    }
    @Test public void scheduledSignalFiresFromBackgroundWithTextSoundAndVibration()throws Exception{
        InstrumentationRegistry.getInstrumentation().getUiAutomation().grantRuntimePermission(context.getPackageName(),android.Manifest.permission.POST_NOTIFICATIONS);
        assertEquals(android.content.pm.PackageManager.PERMISSION_GRANTED,context.checkSelfPermission(android.Manifest.permission.USE_EXACT_ALARM));
        android.app.AlarmManager alarms=(android.app.AlarmManager)context.getSystemService(Context.ALARM_SERVICE);assertTrue(alarms.canScheduleExactAlarms());
        android.media.AudioManager audio=(android.media.AudioManager)context.getSystemService(Context.AUDIO_SERVICE);int previous=audio.getRingerMode();audio.setRingerMode(android.media.AudioManager.RINGER_MODE_NORMAL);
        Event event=new Event();LocalDateTime now=LocalDateTime.now(),at=now.plusMinutes(1).withSecond(0).withNano(0);if(Duration.between(now,at).getSeconds()<15)at=at.plusMinutes(1);event.start=at.toLocalDate();event.time=at.toLocalTime();event.alarm=true;event.title="Сигнал из фона";event.description="Назначенное напоминание с описанием";
        try(ActivityScenario<MainActivity> main=launchMain()){
            main.onActivity(a->{a.repo.events.add(event);a.repo.save();});
            shell("am start -W -a android.intent.action.MAIN -c android.intent.category.HOME");Scheduler.reschedule(context);
            android.app.AlarmManager.AlarmClockInfo clock=alarms.getNextAlarmClock();assertNotNull(clock);assertEquals(at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),clock.getTriggerTime());
            android.app.NotificationManager manager=(android.app.NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
            long deadline=android.os.SystemClock.uptimeMillis()+95000;android.service.notification.StatusBarNotification notice=null;
            do{notice=Arrays.stream(manager.getActiveNotifications()).filter(n->n.getId()==AlarmService.NOTICE_ID).findFirst().orElse(null);if(notice!=null&&context.getSharedPreferences("alarm-output",0).getBoolean("soundStarted",false))break;android.os.SystemClock.sleep(100);}while(android.os.SystemClock.uptimeMillis()<deadline);
            assertNotNull("Scheduled signal must publish while app is in background",notice);assertNotNull(AlarmService.activeIntent(context));assertTrue("Default signal must play from background",context.getSharedPreferences("alarm-output",0).getBoolean("soundStarted",false));assertTrue(context.getSharedPreferences("alarm-output",0).getBoolean("vibrationRequested",false));
            android.app.Notification notification=notice.getNotification();assertEquals(event.title,notification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString());assertEquals(event.description,notification.extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT).toString());assertNull(notification.extras.getParcelable(android.app.Notification.EXTRA_MEDIA_SESSION));
            shell("cmd statusbar expand-notifications");assertFalse(notificationBounds(event.title).isEmpty());screenshot("signal-scheduled-background");shell("cmd statusbar collapse");
        }finally{Scheduler.stop(context,event.id,event.start);awaitSignalStopped();audio.setRingerMode(previous);}
    }
    @Test public void refusedServiceFallbackHasAudibleCardAndCanBeStopped()throws Exception{
        InstrumentationRegistry.getInstrumentation().getUiAutomation().grantRuntimePermission(context.getPackageName(),android.Manifest.permission.POST_NOTIFICATIONS);
        android.media.AudioManager audio=(android.media.AudioManager)context.getSystemService(Context.AUDIO_SERVICE);int previous=audio.getRingerMode();audio.setRingerMode(android.media.AudioManager.RINGER_MODE_NORMAL);
        Event event=new Event();event.title="Резервный сигнал";event.description="Описание резервного уведомления";event.alarm=true;Repository repo=new Repository(context);repo.events.add(event);repo.save();
        try{
            Scheduler.alarmFallback(context,event,event.start);android.app.NotificationManager manager=(android.app.NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);android.service.notification.StatusBarNotification posted=null;long ready=android.os.SystemClock.uptimeMillis()+5000;
            do{posted=Arrays.stream(manager.getActiveNotifications()).filter(n->n.getId()==2&&Scheduler.key(event.id,event.start).equals(n.getTag())).findFirst().orElse(null);if(posted!=null)break;android.os.SystemClock.sleep(50);}while(android.os.SystemClock.uptimeMillis()<ready);
            assertNotNull("Fallback card must be published",posted);android.app.Notification notice=posted.getNotification();assertEquals("Напоминание",notice.extras.getCharSequence(android.app.Notification.EXTRA_SUB_TEXT).toString());assertEquals(R.drawable.ic_notification_reminder,notice.getSmallIcon().getResId());
            android.app.NotificationChannel channel=manager.getNotificationChannel(notice.getChannelId());assertNotNull(channel.getSound());assertTrue("Fallback channel must enable vibration",channel.shouldVibrate());assertEquals(event.title,notice.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString());assertEquals(event.description,notice.extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT).toString());assertNotNull(notice.contentIntent);assertNotNull(notice.deleteIntent);notice.deleteIntent.send();
            long deadline=android.os.SystemClock.uptimeMillis()+5000;while((!Scheduler.stopped(context,event.id,event.start)||Arrays.stream(manager.getActiveNotifications()).anyMatch(n->n.getId()==2&&Scheduler.key(event.id,event.start).equals(n.getTag())))&&android.os.SystemClock.uptimeMillis()<deadline)android.os.SystemClock.sleep(50);assertTrue("Dismissal must stop future signal attempts",Scheduler.stopped(context,event.id,event.start));assertFalse("Dismissed fallback card must disappear",Arrays.stream(manager.getActiveNotifications()).anyMatch(n->n.getId()==2&&Scheduler.key(event.id,event.start).equals(n.getTag())));
        }finally{Scheduler.stop(context,event.id,event.start);audio.setRingerMode(previous);}
    }
    @Test public void monthAgendaFiltersDatesStylesStatesAndOpensDetails()throws Exception{
        try(ActivityScenario<MainActivity> main=launchMain()){
            final YearMonth month=YearMonth.now();Event late=new Event();late.start=LocalDate.now();late.time=LocalTime.MIN;late.title="Проверить почту";
            Event done=new Event();done.start=month.atDay(1);done.title="Выполненная задача";done.completed.put(done.start,System.currentTimeMillis());
            Event future=new Event();future.start=month.atEndOfMonth();future.time=LocalTime.of(23,59);future.title="План месяца";
            Event other=new Event();other.start=month.plusMonths(1).atDay(1);other.title="Другой месяц";
            Event repeat=new Event();repeat.start=month.atDay(1);repeat.repeat=Event.Repeat.WEEKLY;repeat.until=month.atEndOfMonth();repeat.title="Повтор недели";
            main.onActivity(a->{a.repo.events.addAll(Arrays.asList(late,done,future,other,repeat));a.repo.save();a.first=month;a.scale=1;a.render();});InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            main.onActivity(a->{assertNotNull(a.monthReminderList);List<android.widget.TextView> rows=new ArrayList<>();for(int n=0;n<a.monthReminderList.getChildCount();n++){android.view.View v=a.monthReminderList.getChildAt(n);if(v.getTag() instanceof Repository.Occurrence)rows.add((android.widget.TextView)v);}
                assertEquals(3+Recurrence.dates(repeat,month.atDay(1),month.atEndOfMonth()).size(),rows.size());assertFalse(rows.stream().anyMatch(v->v.getText().toString().contains(other.title)));assertTrue(rows.get(rows.size()-1).getText().toString().endsWith(done.title));
                android.widget.TextView lateRow=rows.stream().filter(v->((Repository.Occurrence)v.getTag()).event.id.equals(late.id)).findFirst().orElseThrow();assertEquals(late.start.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM",new Locale("ru")))+" — "+late.title,lateRow.getText().toString());assertEquals(0xFFBF3F4B,lateRow.getCurrentTextColor());
                android.widget.TextView doneRow=rows.get(rows.size()-1);assertEquals(0xFF8C96A5,doneRow.getCurrentTextColor());assertTrue((doneRow.getPaintFlags()&android.graphics.Paint.STRIKE_THRU_TEXT_FLAG)!=0);
            });screenshot("calendar-month-agenda");
            onView(withText(late.start.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM",new Locale("ru")))+" — "+late.title)).perform(scrollTo(),click());onView(withText("Выполнено")).inRoot(isDialog()).perform(scrollTo(),click());assertTrue(new Repository(context).find(late.id).completed.containsKey(late.start));
            main.onActivity(a->{a.first=month.plusMonths(2);a.render();});onView(withText("В этом месяце напоминаний нет")).check(matches(isDisplayed()));
            main.onActivity(a->{a.scale=3;a.render();assertNull(a.monthReminderList);});
        }
    }
    private void awaitSignalStopped(){long deadline=android.os.SystemClock.uptimeMillis()+10000;while(context.getSharedPreferences("alarm-output",0).getBoolean("soundStarted",false)&&android.os.SystemClock.uptimeMillis()<deadline)android.os.SystemClock.sleep(50);InstrumentationRegistry.getInstrumentation().waitForIdleSync();}
    @Test public void managerFiltersRemainReadableAtLargeText()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->{a.repo.textScale=1.15f;a.tab=1;a.render();});
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            activity.onActivity(a->{
                String[] labels={"Предстоящие","Прошедшие","Повторяющиеся","Все"};
                android.graphics.Rect[] bounds=new android.graphics.Rect[4];
                for(int i=0;i<4;i++){
                    ArrayList<android.view.View> candidates=new ArrayList<>();
                    a.root.findViewsWithText(candidates,labels[i],android.view.View.FIND_VIEWS_WITH_TEXT);
                    // FIND_VIEWS_WITH_TEXT also matches substrings (e.g. "Все" in "во всех годах").
                    ArrayList<android.view.View> matches=new ArrayList<>();
                    for(android.view.View candidate:candidates)
                        if(candidate instanceof android.widget.Button && labels[i].contentEquals(((android.widget.Button)candidate).getText()))
                            matches.add(candidate);
                    assertEquals("Must show one exact filter button for "+labels[i],1,matches.size());
                    assertTrue(matches.get(0) instanceof android.widget.Button);
                    android.widget.Button button=(android.widget.Button)matches.get(0);
                    assertTrue("Manager filter must be 48dp tall",button.getHeight()>=a.dp(48));
                    assertTrue("Manager filter must be wide enough",button.getWidth()>=a.dp(130));
                    assertTrue("Manager filter text must fit: "+labels[i],button.getPaint().measureText(labels[i])<=button.getWidth()-button.getPaddingLeft()-button.getPaddingRight());
                    bounds[i]=new android.graphics.Rect();
                    assertTrue("Manager filter must be visible",button.getGlobalVisibleRect(bounds[i]));
                }
                assertEquals(bounds[0].top,bounds[1].top);
                assertEquals(bounds[2].top,bounds[3].top);
                assertTrue("Second row must be below the first",bounds[2].top>bounds[0].bottom);
            });
            screenshot("reminders-manager-filters-large");
            onView(withText("Повторяющиеся")).perform(click());
            activity.onActivity(a->assertEquals(2,a.section));
        }
    }
    @Test public void managerCardsMakePeriodStateAndSearchUnderstandable()throws Exception{
        Repository stored=new Repository(context);
        Event upcoming=new Event();upcoming.title="Будущая задача";upcoming.start=LocalDate.now().plusDays(2);
        Event past=new Event();past.title="Прошедшая задача";past.start=LocalDate.now().minusDays(2);past.completed.put(past.start,System.currentTimeMillis());
        stored.events.add(upcoming);stored.events.add(past);stored.save();
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->{a.tab=1;a.section=0;a.allYears=false;a.query="";a.managerYear=LocalDate.now().getYear();a.render();});
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            onView(withContentDescription("Предыдущий год напоминаний")).check((v,e)->{if(e!=null)throw e;assertTrue(v.getWidth()>=context.getResources().getDisplayMetrics().density*48);});
            onView(withContentDescription("Следующий год напоминаний")).check((v,e)->{if(e!=null)throw e;assertTrue(v.getWidth()>=context.getResources().getDisplayMetrics().density*48);});
            onView(withText("Будущая задача")).check(matches(isDisplayed()));
            onView(withText("Прошедшая задача")).check(doesNotExist());
            onView(withText("Предстоящие · "+LocalDate.now().getYear()+" · найдено: 1")).check(matches(isDisplayed()));
            screenshot("reminders-manager-clean");
            onView(withText("Прошедшие")).perform(click());
            onView(withText("Прошедшая задача")).check(matches(isDisplayed()));onView(withText("Прошедшие · "+LocalDate.now().getYear()+" · найдено: 1")).check(matches(isDisplayed()));screenshot("reminders-manager-past");
            onView(withText("Искать во всех годах")).perform(click());
            activity.onActivity(a->{ArrayList<android.view.View> controls=new ArrayList<>();a.root.findViewsWithText(controls,"Следующий год напоминаний",android.view.View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);assertEquals(1,controls.size());assertFalse(controls.get(0).isEnabled());});
            onView(withText("Все годы")).check(matches(isDisplayed()));
        }
    }

    @Test public void managerYearAndSettingsCardsAreCompactAndUsable()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->{a.tab=1;a.allYears=false;a.render();});
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            activity.onActivity(a->{
                android.widget.LinearLayout period=(android.widget.LinearLayout)a.body.getChildAt(1);
                assertEquals(0,period.getPaddingTop());assertEquals(0,period.getPaddingBottom());
                assertTrue("Year selector is now a single compact row",period.getHeight()<=a.dp(64));
                assertEquals("Year selector must have no checkbox row below",1,period.getChildCount());
                android.widget.LinearLayout years=(android.widget.LinearLayout)period.getChildAt(0);
                assertTrue("Previous year arrow keeps 48dp tap target",years.getChildAt(0).getHeight()>=a.dp(48));
                assertTrue("Next year arrow keeps 48dp tap target",years.getChildAt(2).getHeight()>=a.dp(48));
                assertTrue("All-years checkbox stays in same row",years.getChildAt(3) instanceof android.widget.CheckBox);
                assertTrue("All-years checkbox is at least 48dp tall",years.getChildAt(3).getHeight()>=a.dp(48));
            });
            screenshot("reminders-year-compact");
            onView(withText("Искать во всех годах")).perform(click());
            activity.onActivity(a->assertTrue("All-year search still works",a.allYears));
            navigate("Настройки");
            activity.onActivity(a->{
                android.widget.LinearLayout list=(android.widget.LinearLayout)((android.widget.ScrollView)a.body.getChildAt(0)).getChildAt(0);
                for(int index:new int[]{1,2,4,5,6,7,9,11,12}){
                    android.view.View card=list.getChildAt(index);
                    assertEquals("Compact row top padding",a.dp(6),card.getPaddingTop());
                    assertEquals("Compact row bottom padding",a.dp(6),card.getPaddingBottom());
                    assertTrue("Settings card remains at least 48dp tappable",card.getHeight()>=a.dp(48));
                }
                assertTrue("Single-line settings card should not be excessively tall",list.getChildAt(2).getHeight()<=a.dp(72));
            });
            screenshot("settings-compact");
            activity.onActivity(a->{a.repo.textScale=1.15f;a.render();});
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            onView(withContentDescription("Размер текста")).check(matches(isDisplayed()));
            screenshot("settings-compact-large-text");
        }
    }

    @Test public void repeatingIndicatorIsInlineAndReadableWithLargeText()throws Exception{
        Repository stored=new Repository(context);
        Event recurring=new Event();recurring.title="Регулярная встреча с подробным названием";
        recurring.start=LocalDate.now().plusDays(1);recurring.until=recurring.start.plusDays(2);
        recurring.time=LocalTime.of(14,30);recurring.repeat=Event.Repeat.DAILY;
        stored.events.add(recurring);stored.save();
        try(ActivityScenario<MainActivity> activity=launchMain()){
            activity.onActivity(a->{a.tab=1;a.section=3;a.managerYear=recurring.start.getYear();a.render();});
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            activity.onActivity(a->assertInlineRecurrenceCard(a,recurring.title,false));
            screenshot("reminders-repeat-inline");
            activity.onActivity(a->{a.repo.textScale=1.3f;a.render();});
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            activity.onActivity(a->{
                assertInlineRecurrenceCard(a,recurring.title,true);
                android.widget.LinearLayout period=(android.widget.LinearLayout)a.body.getChildAt(1);
                android.widget.LinearLayout years=(android.widget.LinearLayout)period.getChildAt(0);
                android.widget.CheckBox all=(android.widget.CheckBox)years.getChildAt(3);
                assertTrue("Large-font checkbox must not be clipped",all.getLayout()!=null&&
                    all.getLayout().getLineBottom(all.getLayout().getLineCount()-1)<=all.getHeight()-all.getPaddingTop()-all.getPaddingBottom());
                assertTrue("48dp year arrows also at large text",years.getChildAt(0).getHeight()>=a.dp(48)&&years.getChildAt(2).getHeight()>=a.dp(48));
            });
            screenshot("reminders-repeat-inline-large-text");
            onView(withText("Искать во всех годах")).perform(click());
            activity.onActivity(a->assertTrue("Inline checkbox remains functional at large text",a.allYears));
        }
    }
    private void assertInlineRecurrenceCard(MainActivity activity,String title,boolean largeText){
        ArrayList<android.view.View> found=new ArrayList<>();
        activity.root.findViewsWithText(found,"Напоминание: "+title,android.view.View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        android.widget.LinearLayout card=null;
        for(android.view.View view:found)
            if(("Напоминание: "+title+", ").equals(view.getContentDescription()==null?null:
                    view.getContentDescription().toString().substring(0,Math.min(view.getContentDescription().length(),("Напоминание: "+title+", ").length()))))
                card=(android.widget.LinearLayout)view;
        assertNotNull("Recurring card must appear",card);
        assertEquals("No second row for the recurrence indicator",1,card.getChildCount());
        android.widget.LinearLayout line=(android.widget.LinearLayout)card.getChildAt(0);
        assertEquals("Time, title, repeat icon, arrow",4,line.getChildCount());
        android.widget.TextView name=(android.widget.TextView)line.getChildAt(1);
        android.widget.TextView badge=(android.widget.TextView)line.getChildAt(2);
        assertEquals("Повторяется",badge.getContentDescription().toString());
        assertEquals("Indicator and title are on same row",name.getParent(),badge.getParent());
        assertTrue("Recurrence badge stays visible",badge.getWidth()>=activity.dp(32));
        assertTrue("Title must have some readable space",name.getWidth()>=activity.dp(72));
        assertTrue("Title fits available height",name.getBottom()<=line.getHeight());
        assertTrue("Recurrence card height should be compact",card.getHeight()<=activity.dp(largeText?100:80));
    }
    @Test public void launcherIconHasBalancedSideMargins(){
        android.graphics.drawable.Drawable icon=context.getDrawable(R.drawable.ic_dharma);
        Bitmap bmp=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888);android.graphics.Canvas canvas=new android.graphics.Canvas(bmp);
        icon.setBounds(0,0,256,256);icon.draw(canvas);int left=256,right=-1;
        for(int y=0;y<256;y++)for(int x=0;x<256;x++)if(android.graphics.Color.alpha(bmp.getPixel(x,y))>80){left=Math.min(left,x);right=Math.max(right,x);}
        assertTrue("Free left padding around logo",left>=18);assertTrue("Free right padding around logo",255-right>=18);
        assertTrue("Equal side padding",Math.abs(left-(255-right))<=2);bmp.recycle();
    }
    @Test public void bottomNavigationRemembersManagerFiltersAcrossTabsAndRecreation()throws Exception{
        try(ActivityScenario<MainActivity> activity=launchMain()){
            navigate("Напоминания");
            onView(withHint("Название, описание или дата")).perform(replaceText("Контроль"),closeSoftKeyboard());
            onView(withText("Искать во всех годах")).perform(click());
            activity.onActivity(a->{a.managerYear=2027;a.section=3;a.render();});
            navigate("Календарь");navigate("Настройки");navigate("Напоминания");
            activity.onActivity(a->{assertEquals("Контроль",a.query);assertTrue(a.allYears);assertEquals(2027,a.managerYear);assertEquals(3,a.section);});
            onView(withHint("Название, описание или дата")).check(matches(withText("Контроль")));
            activity.recreate();InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            activity.onActivity(a->{assertEquals(1,a.tab);assertEquals("Контроль",a.query);assertTrue(a.allYears);assertEquals(2027,a.managerYear);assertEquals(3,a.section);});
            screenshot("bottom-navigation-manager-state");
        }
    }
    private void navigate(String label){onView(withContentDescription("Раздел: "+label)).perform(click());}
    private void awaitKeyguard(boolean locked){
        android.app.KeyguardManager manager=(android.app.KeyguardManager)context.getSystemService(Context.KEYGUARD_SERVICE);long deadline=android.os.SystemClock.uptimeMillis()+10000;
        while(manager.isKeyguardLocked()!=locked&&android.os.SystemClock.uptimeMillis()<deadline)android.os.SystemClock.sleep(50);
        assertEquals("Keyguard must reach requested state",locked,manager.isKeyguardLocked());
    }
    private void unlockTestDisplay()throws Exception{
        shell("locksettings set-disabled true");shell("input keyevent KEYCODE_WAKEUP");shell("wm dismiss-keyguard");awaitKeyguard(false);
    }
    private String calendarFixture(int year)throws Exception{try(InputStream in=InstrumentationRegistry.getInstrumentation().getContext().getAssets().open("calendar-"+year+".xml");ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] bytes=new byte[4096];int n;while((n=in.read(bytes))!=-1)out.write(bytes,0,n);return out.toString("UTF-8");}}

    private ActivityScenario<MainActivity> launchMain(){
        ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class);
        try{awaitWindowFocus(scenario);return scenario;}catch(AssertionError error){scenario.close();throw error;}
    }
    private <A extends android.app.Activity> void awaitWindowFocus(ActivityScenario<A> scenario){
        java.util.concurrent.atomic.AtomicBoolean focused=new java.util.concurrent.atomic.AtomicBoolean();
        long deadline=android.os.SystemClock.uptimeMillis()+10000;
        do{scenario.onActivity(a->focused.set(a.hasWindowFocus()));if(focused.get())return;android.os.SystemClock.sleep(50);}while(android.os.SystemClock.uptimeMillis()<deadline);
        fail("Activity must have window focus before UI interaction");
    }
    private void screenshot(String name)throws Exception{android.os.SystemClock.sleep(500);InstrumentationRegistry.getInstrumentation().waitForIdleSync();Bitmap bitmap=InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();File directory=new File(context.getExternalFilesDir(null),"screenshots");directory.mkdirs();File file=new File(directory,name+".png");try(FileOutputStream out=new FileOutputStream(file)){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();shell("mkdir -p /data/local/tmp/calendar-screenshots");String target="/data/local/tmp/calendar-screenshots/"+name+".png";shell("cp "+file.getAbsolutePath()+" "+target);assertEquals(target,shell("ls "+target));}
    private String shell(String command)throws Exception{try(InputStream in=new android.os.ParcelFileDescriptor.AutoCloseInputStream(InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand(command));ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] bytes=new byte[4096];int n;while((n=in.read(bytes))!=-1)out.write(bytes,0,n);return out.toString("UTF-8").trim();}}
}

