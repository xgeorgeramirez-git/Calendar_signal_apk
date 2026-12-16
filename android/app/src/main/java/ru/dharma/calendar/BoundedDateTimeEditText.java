package ru.dharma.calendar;

import android.content.Context;
import android.text.InputFilter;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MotionEvent;
import android.widget.EditText;
import ru.dharma.calendar.core.DateTimeInput;

/** One familiar field, with independently bounded, selectable date/time parts. */
final class BoundedDateTimeEditText extends EditText {
    private final boolean time;
    private boolean changingSelection;
    BoundedDateTimeEditText(Context context,boolean time){
        super(context);this.time=time;
        setFilters(new InputFilter[]{(source,start,end,dest,dstart,dend)->{
            String before=dest.subSequence(0,dstart).toString(),after=dest.subSequence(dend,dest.length()).toString();
            String candidate=before+source.subSequence(start,end)+after,formatted=DateTimeInput.formatPartial(candidate,time);
            if(!DateTimeInput.accepts(formatted,time)){
                setError(time?"Часы 00–23, минуты 00–59":"День и месяц должны существовать; год 2026–2100");
                return dest.subSequence(dstart,dend);
            }
            setError(null);
            if(!formatted.equals(candidate)&&formatted.startsWith(before)&&formatted.endsWith(after))return formatted.substring(before.length(),formatted.length()-after.length());
            return null;
        }});
        setOnFocusChangeListener((view,focused)->{if(!focused)normalize();});
        if(time)addTextChangedListener(new TextWatcher(){
            private boolean hoursEdited;
            private String previous;
            public void beforeTextChanged(CharSequence s,int start,int count,int after){
                previous=s.toString();int colon=previous.indexOf(':');
                hoursEdited=!changingSelection&&hasFocus()&&after>0&&(colon<0?start<2:start<=colon);
            }
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable s){
                String value=s.toString();
                if(hoursEdited&&!value.equals(previous)&&value.indexOf(':')==2){
                    post(()->{if(hasFocus()&&value.equals(getText().toString())&&getSelectionStart()<=3)setSelection(3,value.length());});
                }
            }
        });
    }
    @Override protected void onSelectionChanged(int start,int end){
        super.onSelectionChanged(start,end);
        if(!time||changingSelection||getText()==null)return;
        String value=getText().toString();int colon=value.indexOf(':');
        if(colon==1&&start>colon){
            changingSelection=true;
            try{getText().insert(0,"0");setSelection(start+1,end+1);}finally{changingSelection=false;}
        }
    }
    void normalize(){String value=getText().toString(),normalized=DateTimeInput.normalize(value,time);if(!value.equals(normalized))setText(normalized);}
    @Override public boolean onTouchEvent(MotionEvent event){
        boolean handled=super.onTouchEvent(event);
        if(event.getAction()==MotionEvent.ACTION_UP){
            String value=getText().toString();char separator=time?':':'.';int at=getOffsetForPosition(event.getX(),event.getY());
            int start=value.lastIndexOf(separator,Math.max(0,at-1))+1,end=value.indexOf(separator,at);
            if(end<0)end=value.length();if(start<=end)setSelection(start,end);
        }
        return handled;
    }
}
