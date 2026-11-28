package uk.co.palette.spectrogram;

import bitwig.obf.dwF;
import bitwig.obf.dvR;
import java.util.Map;

/** Literal tooltip text attached to each native setting row and its hit-test children. */
final class SettingsHelp {
    private static final Map<String,String> HELP=Map.ofEntries(
        Map.entry("Clip view","Choose what audio clips show by default. Select one clip and press Shift+W to switch its view."),
        Map.entry("Top bar","Full size draws the spectrum behind the clip name. Standard keeps Bitwig’s solid title bar above the audio."),
        Map.entry("Label size","Auto grows the Hz text as the lane gets taller. Normal and Large use fixed sizes."),
        Map.entry("Detail","Fast loads sooner. Balanced suits everyday editing. Fine adds time, pitch and bass detail. Custom uses the time step, FFT size and bass settings under Tuning · analysis."),
        Map.entry("Colour","Warm highlights peaks in yellow. Cool goes from blue to cyan. Gold is amber, and Yellow is lemon-yellow. Purple and Green use their own colour ranges. Grayscale shows intensity without hue. Track colour tints each clip from its track."),
        Map.entry("Palette","Warm is the original red and yellow palette. Track colour uses the track’s current colour for strong frequencies."),
        Map.entry("Range","Choose which frequencies fill the clip height. Bass spreads 20–250 Hz over the whole clip so kick tails are easier to see."),
        Map.entry("Hz labels","Show or hide frequency labels at the left edge of clips. A clip with its own right-click ruler setting keeps that choice."),
        Map.entry("Background","Darken the spectrogram background to make stronger frequencies stand out."),
        Map.entry("Sensitivity","Raise sensitivity to reveal quiet sounds. Lower it if too much of the spectrum appears bright. Playback gain stays the same."),
        Map.entry("Channels","Combined averages the energy of both channels. Left or Right isolates one channel. Follow Bitwig uses its native lane layout."),
        Map.entry("Time step","Samples between measurements. Smaller steps show closely spaced hits more clearly and take longer to analyse."),
        Map.entry("FFT size","Samples per frequency measurement. Larger sizes separate nearby pitches. Smaller sizes keep the timing of short attacks clearer."),
        Map.entry("Extra bass detail","Use a longer analysis window below about 250 Hz. This separates low pitches more clearly and takes extra processing."),
        Map.entry("Bass detail","Use a longer analysis window below about 250 Hz to separate low pitches. This takes extra processing."),
        Map.entry("Workers","Choose how many CPU cores can analyse audio together. More workers can load a project faster but leave less headroom for playback."),
        Map.entry("Clip assignment","Manual uses the global settings until you choose a preset. Auto by audio estimates Transient, Rhythmic or Sustained from the sound.")
    );
    static void attach(dwF section,boolean presetPage){
        for(Object child:section.jm_()){
            if(!(child instanceof dwF row))continue;
            String label=findLabel(row);
            if(label==null)continue;
            String text=HELP.get(label);
            if(presetPage&&!label.equals("Clip assignment"))text+=" Inherit uses the global setting for this clip type.";
            if(presetPage&&(label.equals("Time step")||label.equals("FFT size")))text+=" Adapt to detail adjusts it for this sound type.";
            setTooltip(row,text);
        }
    }
    private static String findLabel(dwF widget){
        if(widget instanceof dvR text){
            String label=text.YfP();
            if(label!=null&&HELP.containsKey(label))return label;
        }
        for(Object child:widget.jm_())if(child instanceof dwF nested){
            String label=findLabel(nested);
            if(label!=null)return label;
        }
        return null;
    }
    private static void setTooltip(dwF widget,String text){
        widget.zzi(text);
        for(Object child:widget.jm_())if(child instanceof dwF nested)setTooltip(nested,text);
    }
}
