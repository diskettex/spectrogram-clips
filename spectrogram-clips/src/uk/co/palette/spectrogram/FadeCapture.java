package uk.co.palette.spectrogram;
import bitwig.obf.*;
/** Copies scalar document state on the UI thread; workers never read live document objects. */
final class FadeCapture {
 record State(FadeEnvelope.Curve layer,FadeEnvelope.Curve event,double localStart,double localEnd,
              double layerOffset,double eventOffset,double crossIn,double crossOut,double crossLength,double gain){
  FadeEnvelope map(double sourceStart,double sourceEnd){
   return map(sourceStart,sourceEnd,localStart,localEnd);
  }
  FadeEnvelope map(double sourceStart,double sourceEnd,double localStart,double localEnd){
   if(!Double.isFinite(localStart)||!Double.isFinite(localEnd))return null;
   if(!Double.isFinite(sourceStart)||!Double.isFinite(sourceEnd)||sourceEnd==sourceStart)return null;
   double slope=(localEnd-localStart)/(sourceEnd-sourceStart);
   if(!Double.isFinite(slope)||slope==0)return null;
   // Normalize insignificant pan/zoom floating-point noise in cache keys.
   double intercept=Math.rint((localStart-sourceStart*slope)*1e9)/1e9;
   slope=Math.rint(slope*1e9)/1e9;
   if(!Double.isFinite(intercept)||!Double.isFinite(slope)||slope==0)return null;
   return new FadeEnvelope(layer,event,slope,intercept,layerOffset,eventOffset,crossIn,crossOut,crossLength,gain);
  }
 }
 static State snapshot(NWt layer,MiQ event,CaY loop,boolean clipFades,double shift,double start,double end,double gain){
  if(!(layer instanceof poA l)||!(event instanceof DyF e))return null;
  boolean enabled=layer.MgQ();
  FadeEnvelope.Curve a=enabled?new FadeEnvelope.Curve(l.ckt(),l.MgQ,l.BBg,l.ymo!=fta.beI,l.scr!=fta.beI,l.unz,l.Anf,l.byf,l.Bqk):null;
  FadeEnvelope.Curve b=enabled&&clipFades?new FadeEnvelope.Curve(e.ckt(),e.sCA,e.MgQ,e.Bqk!=fta.beI,e.ymo!=fta.beI,e.BBg,e.unz,e.Anf,e.byf):null;
  return new State(a,b,start,end,loop.sCA(),shift-event.ie(),enabled?loop.jTs():0,enabled?loop.ZRB():0,loop.BBg(),gain);
 }
}
