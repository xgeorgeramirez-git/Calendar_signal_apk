package ru.dharma.calendar;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.time.*;
import java.time.format.TextStyle;
import java.util.*;
import ru.dharma.calendar.core.*;

/** Calendar surface: 1/6/12 fit their viewport; 3 months use a readable vertically scrollable stack. */
public class CalendarGrid extends View {
    interface Listener {void day(LocalDate date);void month(YearMonth month);void swipe(int direction);}
    final Repository repo;final Listener listener;YearMonth first;int count;
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);final List<Hit> hits=new ArrayList<>();float downX,downY;
    float monthHeight(YearMonth month){int offset=month.atDay(1).getDayOfWeek().getValue()-1,weeks=(offset+month.lengthOfMonth()+6)/7;return Math.min(getHeight(),getWidth()/7f*1.08f*weeks+dp(30));}
    static final class Hit{RectF rect;LocalDate date;YearMonth month;Hit(RectF r,LocalDate d,YearMonth m){rect=r;date=d;month=m;}}
    public CalendarGrid(Context c,Repository r,YearMonth first,int count,Listener l){super(c);repo=r;this.first=first;this.count=count;listener=l;setContentDescription("Календарь. Нажмите на дату для свойств дня. Свайп влево или вправо перелистывает месяцы.");setFocusable(true);}
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        if(count==3){int width=MeasureSpec.getSize(widthSpec);int one=Math.max(Math.round(width/7f*.80f*6+dp(54)),Math.round(dp(252)*Math.max(1f,repo.textScale)));setMeasuredDimension(width,one*3+Math.round(dp(20)));return;}
        if(count!=1||MeasureSpec.getMode(heightSpec)==MeasureSpec.EXACTLY){super.onMeasure(widthSpec,heightSpec);return;}
        int width=MeasureSpec.getSize(widthSpec),offset=first.atDay(1).getDayOfWeek().getValue()-1,weeks=(offset+first.lengthOfMonth()+6)/7;
        int desired=Math.round(width/7f*1.08f*weeks+dp(30));
        // Keep a scrollable month agenda, but reclaim space for 48dp navigation targets.
        if(MeasureSpec.getMode(heightSpec)==MeasureSpec.AT_MOST)desired=Math.min(desired,Math.max(0,MeasureSpec.getSize(heightSpec)-(int)dp(190)));
        setMeasuredDimension(width,desired);
    }
    @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);hits.clear();int cols=count==12?3:count==6?2:1,rows=count/cols;float gap=dp(count==3?10:6),cw=(getWidth()-gap*(cols-1))/cols,ch=(getHeight()-gap*(rows-1))/rows;
        for(int m=0;m<count;m++){YearMonth month=first.plusMonths(m);float height=count==1?monthHeight(month):ch;float x=(m%cols)*(cw+gap),y=count==1?0:(m/cols)*(ch+gap);drawMonth(canvas,month,x,y,cw,height);}}
    void drawMonth(Canvas c,YearMonth month,float x,float y,float w,float h){
        paint.setColor(Color.WHITE);float corner=dp(count==1?19:12);c.drawRoundRect(x,y,x+w,y+h,corner,corner,paint);
        int offset=month.atDay(1).getDayOfWeek().getValue()-1,weeks=count<=3?(offset+month.lengthOfMonth()+6)/7:6;float titleH=count==1?0:Math.min(dp(26),h*.16f),weekH=Math.min(dp(count==1?30:24),h*.12f),cellW=w/7,cellH=(h-titleH-weekH)/weeks;
        String title=month.getMonth().getDisplayName(TextStyle.FULL_STANDALONE,new Locale("ru"))+" "+month.getYear();title=title.substring(0,1).toUpperCase(new Locale("ru"))+title.substring(1);
        paint.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));paint.setTextSize(Math.min(dp(count==1?20:count==3?16:12)*repo.textScale,titleH*.55f));paint.setColor(0xFF172540);paint.setTextAlign(Paint.Align.CENTER);if(count!=1){c.drawText(title,x+w/2,y+titleH*.7f,paint);hits.add(new Hit(new RectF(x,y,x+w,y+titleH),null,month));}
        String[] days={"Пн","Вт","Ср","Чт","Пт","Сб","Вс"};paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(Math.min(dp(count<=3?12:8),weekH*.55f));
        for(int i=0;i<7;i++){paint.setColor(i>=5?0xFFA53D55:0xFF637480);c.drawText(days[i],x+(i+.5f)*cellW,y+titleH+weekH*.7f,paint);}
        if(count==1){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(.7f));paint.setColor(0xFFEDF2F7);for(int i=0;i<weeks*7;i++){float left=x+(i%7)*cellW,top=y+titleH+weekH+(i/7)*cellH;RectF empty=new RectF(left+dp(1),top+dp(1),left+cellW-dp(1),top+cellH-dp(1));c.drawRoundRect(empty,dp(8),dp(8),paint);}paint.setStyle(Paint.Style.FILL);}
        for(int n=1;n<=month.lengthOfMonth();n++){LocalDate d=month.atDay(n);int index=offset+n-1;float left=x+(index%7)*cellW,top=y+titleH+weekH+(index/7)*cellH;float inset=dp(count<=3?3:1.2f);RectF r=new RectF(left+inset,top+inset,left+cellW-inset,top+cellH-inset);int active=repo.activeCount(d),type=repo.dayType(d),color=DayStyle.color(type,active,repo.colors.get(d));paint.setStyle(Paint.Style.FILL);paint.setColor(color);float radius=dp(count==1?8:5);c.drawRoundRect(r,radius,radius,paint);
            if(DayStyle.outlined(type,active)){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1));paint.setColor(darker(color));c.drawRoundRect(r,radius,radius,paint);}
            if(d.equals(LocalDate.now())){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(count==1?2:1.4f));paint.setColor(0xFF216BD4);RectF today=new RectF(r);today.inset(dp(2),dp(2));c.drawRoundRect(today,radius-dp(2),radius-dp(2),paint);}
            paint.setStyle(Paint.Style.FILL);paint.setColor(type==DayStyle.HOLIDAY||type==DayStyle.WEEKEND?0xFFA53D55:0xFF1B273B);paint.setTypeface(Typeface.create("sans-serif",active>0||d.equals(LocalDate.now())?Typeface.BOLD:Typeface.NORMAL));paint.setTextSize(Math.min(dp(count==1?23:count==3?16:count==6?12:9)*repo.textScale,Math.min(cellH*.53f,cellW*.6f)));float baseline=top+cellH/2-(paint.ascent()+paint.descent())/2;c.drawText(Integer.toString(n),left+cellW/2,baseline,paint);
            if(count==1 && active>0){
                float dotY=r.bottom-dp(6);
                if(dotY-dp(2)>baseline+paint.descent()){
                    paint.setColor(type==DayStyle.HOLIDAY||type==DayStyle.WEEKEND?0xFFA53D55:0xFF216BD4);
                    c.drawCircle(r.centerX(),dotY,dp(1.8f),paint);
                }
            }
            hits.add(new Hit(new RectF(left,top,left+cellW,top+cellH),d,null));}
    }
    static int darker(int color){return Color.rgb((int)(Color.red(color)*.8),(int)(Color.green(color)*.8),(int)(Color.blue(color)*.8));}
    float dp(float v){return v*getResources().getDisplayMetrics().density;}
    @Override public boolean onTouchEvent(android.view.MotionEvent e){if(e.getAction()==MotionEvent.ACTION_DOWN){downX=e.getX();downY=e.getY();return true;}if(e.getAction()==MotionEvent.ACTION_UP){float dx=e.getX()-downX;if(Math.abs(dx)>dp(55)&&Math.abs(dx)>Math.abs(e.getY()-downY)){listener.swipe(dx<0?1:-1);return true;}for(Hit h:hits)if(h.rect.contains(e.getX(),e.getY())){if(h.date!=null)listener.day(h.date);else listener.month(h.month);performClick();break;}return true;}return true;}
    @Override public boolean performClick(){super.performClick();return true;}
}



