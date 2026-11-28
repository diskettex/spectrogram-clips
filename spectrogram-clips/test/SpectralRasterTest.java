package uk.co.palette.spectrogram;
import java.awt.image.BufferedImage;
import java.util.Arrays;
public class SpectralRasterTest {
 public static void main(String[] args){
  float[] samples=new float[48000];for(int i=0;i<samples.length;i++)samples[i]=(float)Math.sin(2*Math.PI*440*i/48000);
  Spectrum s=Spectrum.analyse(samples,48000);
  for(int width:new int[]{1,511,3001})for(int height:new int[]{1,63,259})for(int q=0;q<3;q++){
   double[] times=new double[width];Arrays.fill(times,.5);Spectrum[] sources=new Spectrum[width];Arrays.fill(sources,s);
   boolean[] shown=new boolean[width];Arrays.fill(shown,true);
   BufferedImage image=SpectralRaster.render(width,height,q,shown,times,sources);
   for(int x=0;x<width;x++)for(int y=0;y<height;y++)if((image.getRGB(x,y)>>>24)!=255)throw new AssertionError("Missing pixel "+x+","+y);
   shown[width/2]=false;image=SpectralRaster.render(width,height,q,shown,times,sources);
   for(int y=0;y<height;y++)if(image.getRGB(width/2,y)!=0)throw new AssertionError("Mask leakage");
  }
  double[] times={.5};Spectrum[] sources={s};
  BufferedImage original=SpectralRaster.render(1,192,2,null,times,sources);
  BufferedImage defaults=SpectralRaster.render(1,192,2,null,times,sources,0,null,HeatPalette.DEFAULT_STYLE);
  BufferedImage cool=SpectralRaster.render(1,192,2,null,times,sources,0,null,new HeatPalette.Style(1,100,6));
  boolean changed=false;
  for(int y=0;y<192;y++){
   if(original.getRGB(0,y)!=defaults.getRGB(0,y))throw new AssertionError("Default style changed");
   changed|=original.getRGB(0,y)!=cool.getRGB(0,y);
  }
  if(!changed)throw new AssertionError("Style ignored by renderer");
  System.out.println("PASS: every pixel covered at 27 zoom/height/quality combinations; hidden columns transparent");
 }
}
