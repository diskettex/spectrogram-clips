package uk.co.palette.spectrogram;
import bml.api.*;
import bitwig.obf.bsD;
import bitwig.obf.dwF;
import bitwig.obf.gum;
import bitwig.obf.SZB;
import com.bitwig.graphics.ijY;
import com.bitwig.base.geom.DoubleRectangle;
import java.util.*;
/** Retain native title labels, allowing the spectral image to extend underneath them. */
public final class HeaderOverlay {
 private record Header(bsD owner,dwF widget,gum item,String name,long height,boolean selected,boolean left,boolean right,
                       DoubleRectangle rect,float opacity,SZB colour,double align,long stamp){}
 private static final Deque<Header> HEADERS=new ArrayDeque<>();
 private static boolean replay;
 private static int diagnostics;
 record Match(int extra,boolean[] columns,List<Header> headers){
  Match tile(int from,int to){return new Match(extra,Arrays.copyOfRange(columns,from,to),List.of());}
  void labels(ijY g){
   replay=true;try{for(Header h:headers)h.owner.beI(g,h.item,h.name,h.height,h.selected,h.left,h.right,h.rect,h.opacity,new SZB(1.,1.,1.,1.),h.align);}finally{replay=false;}
  }
 }
 public static void title(@This bsD owner,@Arg(1) gum item,@Arg(2) String name,@Arg(3) long height,@Arg(4) boolean selected,
    @Arg(5) boolean left,@Arg(6) boolean right,@Arg(7) DoubleRectangle rect,@Arg(8) float opacity,@Arg(9) SZB colour,@Arg(10) double align){
  if(replay||!ViewOptions.fullSize())return;
  if(HEADERS.size()<4)SpectrogramHooks.log("Title owner="+owner.getClass().getName()+" widget="+owner.tWW().getClass().getName()+" rect="+rect+" name="+name);
  HEADERS.addLast(new Header(owner,owner.tWW(),item,name,height,selected,left,right,new DoubleRectangle(rect),opacity,colour,align,System.nanoTime()));
  while(HEADERS.size()>256)HEADERS.removeFirst();
 }
 static Match find(dwF widget,long x,long y,int width,boolean[] expected){
  boolean[] cols=new boolean[width];List<Header> found=new ArrayList<>();int extra=0;
  if(!ViewOptions.fullSize())return new Match(0,cols,List.of());
  long now=System.nanoTime();
  for(Iterator<Header> it=HEADERS.descendingIterator();it.hasNext();){
   Header h=it.next();if(now-h.stamp>1_000_000_000L||h.widget!=widget)continue;
   double top=h.rect.MgQ(),bottom=h.rect.byf();
   if(Math.abs(bottom-y)>3||bottom-top>80||bottom-top<3)continue;
   int a=Math.max(0,(int)Math.ceil(h.rect.sCA()-x)),b=Math.min(width,(int)Math.floor(h.rect.Anf()-x));
   boolean used=false;for(int c=a;c<b;c++)if(expected[c]&&!cols[c]){cols[c]=true;used=true;}
   if(used){found.add(h);extra=Math.max(extra,(int)Math.round(y-top));}
  }
  if(extra==0&&widget instanceof com.bitwig.flt.widget.core.timeline.KSR timeline){
   int titleHeight=timeline.r1f();
   if(titleHeight>0&&titleHeight<80&&y>=titleHeight&&y<=titleHeight+timeline.wGt(2L)){
    extra=(int)y;
    for(int c=0;c<width;c++)cols[c]=expected[c];
   }
  }
  if(diagnostics++<20)SpectrogramHooks.log("Header match y="+y+" headers="+HEADERS.size()+" matched="+found.size()+" extra="+extra);
  return new Match(extra,cols,found);
 }
}
