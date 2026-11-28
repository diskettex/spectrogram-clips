package uk.co.palette.spectrogram;
import java.util.function.DoubleUnaryOperator;
/** Immutable sample-domain envelope. Curve math matches Bitwig 6.1.7 Nur. */
record FadeEnvelope(Curve layer,Curve event,double slope,double intercept,double layerOffset,double eventOffset,
                    double crossIn,double crossOut,double crossLength,double gain) implements DoubleUnaryOperator {
 record Curve(double length,double in,double out,boolean inCos,boolean outCos,double inShape,double outShape,double inPower,double outPower){
  double at(double t){return rise(t-Math.min(0,in),Math.abs(in),inCos,inShape,inPower)
      *rise(length-t,out,outCos,outShape,outPower);}
 }
 static FadeEnvelope canonical(FadeEnvelope e){
  if(e==null)return null;
  Curve a=canonical(e.layer),b=canonical(e.event);
  if(e.crossIn!=0||e.crossOut!=0)return e;
  if(a==null&&b==null)return e.gain==1?null:
      new FadeEnvelope(null,null,1,0,0,0,0,0,0,e.gain);
  // Fold offsets into the affine origin. Inactive curve parameters cannot change samples.
  return new FadeEnvelope(a,b,e.slope,0,a==null?0:round(e.intercept+e.layerOffset),
    b==null?0:round(e.intercept+e.eventOffset),e.crossIn,e.crossOut,
    e.crossOut==0?0:e.crossLength,e.gain);
 }
 private static double round(double d){return Math.rint(d*1e9)/1e9;}
 private static Curve canonical(Curve c){
  if(c==null||c.in==0&&c.out==0)return null;
  return new Curve(c.out==0?0:c.length,c.in,c.out,c.in!=0&&c.inCos,c.out!=0&&c.outCos,
    c.in==0?1:c.inShape,c.out==0?1:c.outShape,c.in==0?1:c.inPower,c.out==0?1:c.outPower);
 }
 static double rise(double t,double length,boolean cosine,double shape,double power){
  if(length==0)return 1;
  if(t<=0)return 0;if(t>=length)return 1;
  double v=cosine?.5-.5*Math.cos(Math.PI*t/length):t/length;
  if(!cosine&&shape==1)return v;
  return shape<1?Math.pow(v,power):1-Math.pow(1-v,power);
 }
 public double applyAsDouble(double seconds){
  double t=seconds*slope+intercept;
  double v=gain;
  if(layer!=null)v*=layer.at(t+layerOffset);
  if(event!=null)v*=event.at(t+eventOffset);
  if(crossIn!=0)v*=rise(t+crossIn,crossIn,true,1,1);
  if(crossOut!=0)v*=rise(crossLength-t,crossOut,true,1,1);
  return v;
 }
}
