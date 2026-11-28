package uk.co.palette.spectrogram;
import java.io.File;
public class TimelineMapTest {
 public static void main(String[] args){
  Object a=new Object(),b=new Object();
  TimelineMap.Source s1=new TimelineMap.Source(new File("test.wav"),0,a),s2=new TimelineMap.Source(new File("test.wav"),0,b);
  TimelineMap m=new TimelineMap(100);
  m.add(100,80,50,2,0,i->i*.01,s1);
  m.add(100,150,50,2,1,i->i*.01,s2);
  if(m.sources[0]!=s1||m.sources[29]!=s1||m.sources[30]!=null||m.sources[50]!=s2||m.sources[99]!=s2)throw new AssertionError("segment coverage");
  if(Math.abs(m.times[0]-.415)>1e-9||Math.abs(m.times[50]-1.015)>1e-9)throw new AssertionError("clipped offset");
  m.add(100,100,100000,4,0,i->i*.001,s1);
  if(m.sources[99]!=s1||Math.abs(m.times[99]-.3985)>1e-9)throw new AssertionError("large zoomed source");
  m.add(100,100,100,1,0,i->i*i*.001,s2);
  if(m.sources[99]!=s2||!Double.isFinite(m.times[99]))throw new AssertionError("nonuniform mapping");
  var retained=new TimelineMap(100);
  var fade=new FadeEnvelope(new FadeEnvelope.Curve(1,.2,0,false,false,1,1,1,1),null,1,0,0,0,0,0,0,1);
  var editedFade=new TimelineMap.Source(s2.file(),s2.channel(),b,fade,true);
  retained.add(100,100,100,1,0,i->i*i*.001,editedFade);
  if(!m.sameAudioAt(retained,99))throw new AssertionError("same audio after a fade edit lost the retained picture");
  retained.add(100,100,100,1,0,i->i*i*.001,s1);
  if(m.sameAudioAt(retained,99))throw new AssertionError("retention reused another clip's picture");
  retained.add(100,100,100,1,1,i->i*i*.001,s2);
  if(m.sameAudioAt(retained,99))throw new AssertionError("retention reused a shifted source");
  var bounds=new TimelineMap.Bounds(100,100);
  var original=new TimelineMap.Source(s2.file(),0,b,null,true,-1,ClipType.Region.WHOLE,-1,null,null,bounds);
  var preview=new TimelineMap.Source(s2.file(),0,new Object(),fade,true,-1,ClipType.Region.WHOLE,-1,null,null,bounds);
  m.add(100,100,100,1,0,i->i*.01,original);
  retained.add(100,100,100,1,0,i->i*.01,preview);
  if(!m.slice(50,100).sameAudioAt(retained.slice(50,100),35))
      throw new AssertionError("native fade preview or narrowed repaint lost the last spectrum");
  System.out.println("PASS: multiple clips, clipped left edge, gap, zoomed width, nonuniform mapping");
 }
}
