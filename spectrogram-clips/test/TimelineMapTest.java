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
  System.out.println("PASS: multiple clips, clipped left edge, gap, zoomed width, nonuniform mapping");
 }
}
