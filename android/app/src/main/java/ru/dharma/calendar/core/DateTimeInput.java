package ru.dharma.calendar.core;

import java.time.*;
import java.time.format.DateTimeFormatter;

/** Bounds partial manual input as well as complete calendar dates. */
public final class DateTimeInput {
    private DateTimeInput(){}
    public static String formatPartial(String value,boolean time){
        int max=time?4:8;
        if(value.matches("[0-9]{0,"+max+"}")){
            if(value.length()<2)return value;
            String result=value.substring(0,2)+(time?":":".");
            if(time||value.length()<4)return result+value.substring(2);
            return result+value.substring(2,4)+"."+value.substring(4);
        }
        if(!time&&value.matches("[0-9]{2}\\.[0-9]{2}"))return value+".";
        return value;
    }
    public static boolean accepts(String value,boolean time){
        if(time){
            if(!value.matches("[0-9]{0,2}(:[0-9]{0,2})?"))return false;
            String[] parts=value.split(":",-1);
            return part(parts[0],23,true)&&(parts.length==1||part(parts[1],59,true));
        }
        if(!value.matches("[0-9]{0,2}(\\.[0-9]{0,2}(\\.[0-9]{0,4})?)?"))return false;
        String[] parts=value.split("\\.",-1);
        if(!part(parts[0],31,false)||parts.length>1&&!part(parts[1],12,false))return false;
        if(parts.length<3)return true;
        String year=parts[2];if(!year.isEmpty()&&(year.compareTo("2026".substring(0,year.length()))<0||year.compareTo("2100".substring(0,year.length()))>0))return false;
        if(year.length()==4&&!parts[0].isEmpty()&&!parts[1].isEmpty()&&Integer.parseInt(parts[0])>0&&Integer.parseInt(parts[1])>0){
            try{LocalDate.of(Integer.parseInt(year),Integer.parseInt(parts[1]),Integer.parseInt(parts[0]));}catch(DateTimeException invalid){return false;}
        }
        return true;
    }
    private static boolean part(String value,int max,boolean zero){
        if(value.isEmpty())return true;int n=Integer.parseInt(value);
        return n<=max&&(zero||n>0||value.length()==1);
    }
    public static String normalize(String value,boolean time){
        if(!accepts(value,time))return value;
        try{
            String[] parts=value.split(time?":":"\\.",-1);
            if(time&&parts.length==2)return LocalTime.of(Integer.parseInt(parts[0]),Integer.parseInt(parts[1])).format(DateTimeFormatter.ofPattern("HH:mm"));
            if(!time&&parts.length==3&&parts[2].length()==4)return LocalDate.of(Integer.parseInt(parts[2]),Integer.parseInt(parts[1]),Integer.parseInt(parts[0])).format(DateTimeFormatter.ofPattern("dd.MM.uuuu"));
        }catch(IllegalArgumentException|DateTimeException incomplete){}
        return value;
    }
}
