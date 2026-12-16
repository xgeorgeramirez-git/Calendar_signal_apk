package ru.dharma.calendar.core;

import java.time.*;

public final class DayStyle {
    public static final int WORK=0, WEEKEND=1, HOLIDAY=2, SHORT=3;
    public static final int BLUE=0xFFDFEFFB, GRAY=0xFFEBEDF0, RED=0xFFF9E1E3, YELLOW=0xFFFFF1CE;
    public static int type(LocalDate date,Integer official,Integer personal) {
        if(official!=null && official==HOLIDAY)return HOLIDAY;
        if(personal!=null)return personal;
        if(official!=null)return official;
        return date.getDayOfWeek().getValue()>=6?WEEKEND:WORK;
    }
    public static int color(int type,int count,Integer custom) {
        switch(type){case WEEKEND:return GRAY;case HOLIDAY:return RED;case SHORT:return YELLOW;default:return count>0?(custom==null?BLUE:custom):0xFFFFFFFF;}
    }
    public static boolean outlined(int type,int count){return count>0 && (type!=WORK || count>=2);}
}
