package ru.dharma.calendar;

import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import ru.dharma.calendar.core.DayStyle;

/** Public, versioned XMLcalendar data; never downloads in the background. */
public class CalendarSource {
    public static String url(int year){return "https://raw.githubusercontent.com/xmlcalendar/data/master/ru/"+year+"/calendar.xml";}
    public JSONObject fetch(int year)throws Exception{
        if(year<2026||year>2100)throw new IllegalArgumentException("Год должен быть в пределах 2026–2100");
        HttpURLConnection connection=(HttpURLConnection)new URL(url(year)).openConnection();
        connection.setConnectTimeout(15000);connection.setReadTimeout(15000);
        connection.setRequestProperty("Accept","application/xml");
        try{
            int status=connection.getResponseCode();
            if(status==404)throw new IOException("Календарь на "+year+" ещё не опубликован источником.");
            if(status!=200)throw new IOException("Источник календаря недоступен (HTTP "+status+"). Попробуйте позже.");
            try(InputStream in=connection.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buffer=new byte[8192];int n;
                while((n=in.read(buffer))!=-1){if(out.size()+n>512*1024)throw new IOException("Источник прислал слишком большой файл");out.write(buffer,0,n);}
                return parse(out.toString("UTF-8"),year);
            }
        }finally{connection.disconnect();}
    }
    public static JSONObject parse(String xml,int year)throws Exception{
        if(year<2026||year>2100||xml.length()>512*1024||xml.contains("<!DOCTYPE")||xml.contains("<!ENTITY"))throw new IOException("Некорректный файл календаря");
        XmlPullParser parser=Xml.newPullParser();parser.setInput(new StringReader(xml));
        Map<String,String> holidays=new HashMap<>();Map<LocalDate,JSONObject> special=new TreeMap<>();String published=null;boolean root=false;
        for(int token=parser.getEventType();token!=XmlPullParser.END_DOCUMENT;token=parser.next()){
            if(token!=XmlPullParser.START_TAG)continue;
            String name=parser.getName();
            if(name.equals("calendar")){
                if(root||parser.getDepth()!=1||!Integer.toString(year).equals(parser.getAttributeValue(null,"year"))||!"ru".equals(parser.getAttributeValue(null,"country"))||!"ru".equals(parser.getAttributeValue(null,"lang")))throw new IOException("Год или страна источника не совпадает с запросом");
                root=true;published=parser.getAttributeValue(null,"date");LocalDate.parse(published,DateTimeFormatter.ofPattern("uuuu.MM.dd"));
            }else if(name.equals("holiday")){
                String id=parser.getAttributeValue(null,"id"),title=parser.getAttributeValue(null,"title");
                if(!root||id==null||title==null||title.trim().isEmpty()||title.length()>200||holidays.put(id,title)!=null)throw new IOException("Некорректный список праздников");
            }else if(name.equals("day")){
                String day=parser.getAttributeValue(null,"d"),kind=parser.getAttributeValue(null,"t"),holiday=parser.getAttributeValue(null,"h"),from=parser.getAttributeValue(null,"f");
                LocalDate date=date(year,day);int type;
                if("1".equals(kind))type=holiday==null?DayStyle.WEEKEND:DayStyle.HOLIDAY;
                else if("2".equals(kind))type=DayStyle.SHORT;
                else if("3".equals(kind))type=DayStyle.WORK;
                else throw new IOException("Неизвестный тип дня в источнике");
                String title=holiday==null?"":holidays.get(holiday);if(title==null)throw new IOException("Неизвестное название праздника");
                JSONObject entry=new JSONObject().put("type",type).put("name",title);
                if(from!=null)entry.put("from",date(year,from).toString());
                if(special.put(date,entry)!=null)throw new IOException("Повторяющаяся дата в источнике");
            }
        }
        if(!root||holidays.size()!=8||special.size()<14)throw new IOException("Неполный производственный календарь");
        JSONObject days=new JSONObject();LocalDate first=LocalDate.of(year,1,1),end=first.plusYears(1);
        for(LocalDate d=first;d.isBefore(end);d=d.plusDays(1)){
            JSONObject entry=special.get(d);
            if(entry==null)entry=new JSONObject().put("type",d.getDayOfWeek().getValue()>=6?DayStyle.WEEKEND:DayStyle.WORK).put("name","");
            days.put(d.toString(),entry);
        }
        StringBuilder hash=new StringBuilder();for(byte value:MessageDigest.getInstance("SHA-256").digest(xml.getBytes(StandardCharsets.UTF_8)))hash.append(String.format(Locale.ROOT,"%02x",value&255));
        return new JSONObject().put("year",year).put("source",url(year)).put("provider","XMLcalendar").put("published",published).put("revision",hash.toString()).put("checkedAt",Instant.now().toString()).put("days",days).put("choices",new JSONObject()).put("held",new JSONObject());
    }
    private static LocalDate date(int year,String value)throws IOException{
        try{if(value==null||!value.matches("[0-9]{2}\\.[0-9]{2}"))throw new IllegalArgumentException();return LocalDate.of(year,Integer.parseInt(value.substring(0,2)),Integer.parseInt(value.substring(3,5)));}catch(Exception error){throw new IOException("Некорректная дата в источнике",error);}
    }
}
