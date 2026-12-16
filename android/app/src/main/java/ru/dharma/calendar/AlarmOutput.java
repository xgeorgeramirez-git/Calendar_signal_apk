package ru.dharma.calendar;

import android.content.Context;
import android.media.*;
import android.net.Uri;
import android.os.*;
import ru.dharma.calendar.core.SignalPolicy;

/** Audio and attentional vibration owned by the foreground alarm service. */
final class AlarmOutput {
    private final Context context;private final AudioManager audio;private final Vibrator vibrator;
    private final Repository settings;
    private MediaPlayer player;private AudioFocusRequest focus;
    Runnable onFocusLost;boolean vibrationRequested;String error="";
    AlarmOutput(Context context){this.context=context;settings=new Repository(context);audio=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);vibrator=Build.VERSION.SDK_INT>=31?((VibratorManager)context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE)).getDefaultVibrator():(Vibrator)context.getSystemService(Context.VIBRATOR_SERVICE);}
    static AudioAttributes attributes(){return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();}
    void preview(SignalPolicy.Mode mode,int volume){settings.signalVolume=volume;start(mode);}
    void start(SignalPolicy.Mode mode){
        if(mode==SignalPolicy.Mode.QUIET)return;
        if(vibrator!=null&&vibrator.hasVibrator())try{vibrator.vibrate(VibrationEffect.createWaveform(signalVibration(settings.vibrationPattern),0),attributes());vibrationRequested=true;}catch(RuntimeException ex){error="Не удалось включить вибрацию";}
        if(mode!=SignalPolicy.Mode.SOUND_AND_VIBRATION)return;
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attributes()).setOnAudioFocusChangeListener(change->{if(change==AudioManager.AUDIOFOCUS_LOSS||change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT){releasePlayer();error="Звук приостановлен Android";if(onFocusLost!=null)onFocusLost.run();}}).build();
        if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){error="Android не разрешил воспроизведение звука";return;}
        Uri selected=settings.signalSound.startsWith("content://")?Uri.parse(settings.signalSound):Scheduler.soundUri(context,settings.signalSound);
        if(play(selected))return;
        if(!play(Scheduler.soundUri(context,"alarm_chime")))error="Не удалось воспроизвести звук сигнала";
    }
    private boolean play(Uri uri){
        releasePlayer();try{player=new MediaPlayer();player.setAudioAttributes(attributes());player.setDataSource(context,uri);player.setLooping(true);float gain=settings.signalVolume/100f;player.setVolume(gain,gain);player.prepare();player.start();return player.isPlaying();}catch(Exception ex){releasePlayer();return false;}
    }
    static long[] signalVibration(int choice){long[] pulse=ru.dharma.calendar.core.VibrationPattern.timings(choice);long[] repeated=java.util.Arrays.copyOf(pulse,pulse.length+1);repeated[pulse.length]=1200;return repeated;}
    boolean isPlaying(){return player!=null&&player.isPlaying();}
    private void releasePlayer(){if(player!=null){player.release();player=null;}}
    void stop(){releasePlayer();if(vibrator!=null)vibrator.cancel();if(focus!=null){audio.abandonAudioFocusRequest(focus);focus=null;}}
}
