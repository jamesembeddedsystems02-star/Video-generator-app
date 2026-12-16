package com.knowledgeuniverse.videostudio;

import android.graphics.*;
import android.media.*;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class OfflineRenderer {
    interface Progress { void update(String text); }
    static final class Pcm {
        final byte[] data; final int rate,channels;
        Pcm(byte[] d,int r,int c){data=d;rate=r;channels=c;}
        long frames(){return data.length/(2L*channels);}
    }
    private static void check(AtomicBoolean c)throws IOException{if(c.get()||Thread.currentThread().isInterrupted())throw new IOException("Cancelled");}
    private static String four(RandomAccessFile f)throws IOException{byte[] b=new byte[4];f.readFully(b);return new String(b,StandardCharsets.US_ASCII);}
    private static int le16(RandomAccessFile f)throws IOException{return Short.toUnsignedInt(Short.reverseBytes(f.readShort()));}
    private static long le32(RandomAccessFile f)throws IOException{return Integer.toUnsignedLong(Integer.reverseBytes(f.readInt()));}
    static Pcm readWav(File wav)throws IOException{
        try(RandomAccessFile f=new RandomAccessFile(wav,"r")){
            if(!four(f).equals("RIFF"))throw new IOException("Voice engine did not return RIFF WAV");
            le32(f);if(!four(f).equals("WAVE"))throw new IOException("Invalid WAV");
            int format=0,channels=0,rate=0,bits=0;byte[] data=null;
            while(f.getFilePointer()+8<=f.length()){
                String key=four(f);long size=le32(f),pos=f.getFilePointer();if(size>f.length()-pos)throw new IOException("Truncated WAV");
                if(key.equals("fmt ")&&size>=16){format=le16(f);channels=le16(f);rate=(int)le32(f);le32(f);le16(f);bits=le16(f);}
                if(key.equals("data")){if(size>40_000_000)throw new IOException("Voice clip too large");data=new byte[(int)size];f.readFully(data);}
                f.seek(pos+size+(size&1));
            }
            if(format!=1||bits!=16||(channels!=1&&channels!=2)||rate<8000||rate>48000||data==null||data.length==0||data.length%(channels*2)!=0)throw new IOException("Expected nonempty PCM 16-bit WAV from the local engine");
            return new Pcm(data,rate,channels);
        }
    }
    private static void writeWav(File file,byte[] pcm,int rate,int ch)throws IOException{
        ByteBuffer h=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);h.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(pcm.length+36).put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short)1).putShort((short)ch).putInt(rate).putInt(rate*ch*2).putShort((short)(ch*2)).putShort((short)16).put("data".getBytes(StandardCharsets.US_ASCII)).putInt(pcm.length);
        try(FileOutputStream f=new FileOutputStream(file)){f.write(h.array());f.write(pcm);}
    }
    private static String stamp(long ms){return String.format(Locale.US,"%02d:%02d:%02d,%03d",ms/3600000,(ms/60000)%60,(ms/1000)%60,ms%1000);}
    static void render(String title,List<String> lines,List<File> imgs,List<Pcm> clips,File dir,boolean video,boolean hd,AtomicBoolean cancel,Progress p)throws Exception{
        int rate=clips.get(0).rate,ch=clips.get(0).channels;long[] start=new long[clips.size()+1];long cursor=0;byte[] gap=new byte[(rate/5)*ch*2];ByteArrayOutputStream pcm=new ByteArrayOutputStream();StringBuilder srt=new StringBuilder();
        for(int i=0;i<clips.size();i++){check(cancel);Pcm c=clips.get(i);if(c.rate!=rate||c.channels!=ch)throw new IOException("Voice format changed between scenes");start[i]=cursor;pcm.write(c.data);cursor+=c.frames();srt.append(i+1).append('\n').append(stamp(start[i]*1000/rate)).append(" --> ").append(stamp(cursor*1000/rate)).append('\n').append(lines.get(i)).append("\n\n");if(i+1<clips.size()){pcm.write(gap);cursor+=gap.length/(ch*2L);}if(pcm.size()>60_000_000)throw new IOException("Project is too long for this preview build");}
        start[clips.size()]=cursor;byte[] bytes=pcm.toByteArray();writeWav(new File(dir,"narration.wav"),bytes,rate,ch);
        try(FileOutputStream f=new FileOutputStream(new File(dir,"subtitles.srt"))){f.write(srt.toString().getBytes(StandardCharsets.UTF_8));}
        if(!video)return;
        File silent=new File(dir,"silent.mp4"),a=new File(dir,"audio.m4a");
        p.update("Encoding local voice to AAC…");encodeAudio(bytes,rate,ch,a,cancel);
        p.update("Rendering local video…");encodeVideo(title,lines,imgs,start,rate,hd?1080:720,hd?1920:1280,30,silent,cancel,p);
        check(cancel);mux(silent,a,new File(dir,"video.mp4"),cancel);
    }
    static Bitmap card(String title,String text,int index,int count,int w,int h,File image){
        Bitmap im=image==null?null:BitmapFactory.decodeFile(image.getAbsolutePath());
        try{return drawFrame(title,text,index,count,w,h,im,0.7f,0.0f);}finally{if(im!=null)im.recycle();}
    }
    private static Bitmap drawFrame(String title,String text,int index,int count,int w,int h,Bitmap image,float progress,float total){
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.scale(w/720f,h/1280f);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        c.drawColor(0xff101827);
        p.setShader(new LinearGradient(0,0,720,1280,new int[]{0xff14283d,0xff101827,0xff0c1422},null,Shader.TileMode.CLAMP));c.drawRect(0,0,720,1280,p);p.setShader(null);
        p.setColor(0xff36dfc0);c.drawRoundRect(42,86,263,122,18,18,p);
        p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));p.setTextSize(18);p.setColor(0xff10202d);c.drawText("KNOWLEDGE UNIVERSE",54,110,p);
        for(int j=0;j<5;j++){p.setColor(j<Math.ceil(5f*(index+1)/count)?0xff36dfc0:0xff314357);c.drawRoundRect(504+j*33,99,529+j*33,106,4,4,p);}
        drawWrapped(c,title,42,150,636,148,50,0xfff1f5f9,true);
        String[] words=text.trim().split("\\s+");
        String focus=words.length>0?words[0]:"";
        float fade=Math.min(1f,progress*7f);
        c.save();c.translate(0,18*(1-fade));
        if(image!=null){
            RectF dest=new RectF(58,338,662,814);c.save();Path clip=new Path();clip.addRoundRect(dest,26,26,Path.Direction.CW);c.clipPath(clip);
            float zoom=1.0f+0.10f*progress,scale=Math.max(dest.width()/image.getWidth(),dest.height()/image.getHeight())*zoom;
            float iw=image.getWidth()*scale,ih=image.getHeight()*scale;
            p.setAlpha((int)(255*fade));c.drawBitmap(image,null,new RectF(dest.centerX()-iw/2,dest.centerY()-ih/2,dest.centerX()+iw/2,dest.centerY()+ih/2),p);p.setAlpha(255);c.restore();
        }else{
            p.setColor(0xff172d42);c.drawRoundRect(42,355,678,799,28,28,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor(0xff36dfc0);c.drawRoundRect(42,355,678,799,28,28,p);p.setStyle(Paint.Style.FILL);
            p.setColor(0xff36dfc0);p.setTextSize(24);c.drawText("KEY POINT "+(index+1),74,411,p);
            drawWrapped(c,text,74,458,572,302,44,0xffeff5ff,true);
        }
        c.restore();
        int chunk=Math.max(1,Math.min(7,words.length)),chunks=(words.length+chunk-1)/chunk;
        int offset=Math.min(chunks-1,(int)(progress*chunks))*chunk;
        StringBuilder caption=new StringBuilder();for(int i=offset;i<Math.min(words.length,offset+chunk);i++){if(caption.length()>0)caption.append(' ');caption.append(words[i]);}
        p.setColor(0xcc09131f);c.drawRoundRect(36,855,684,1045,22,22,p);
        drawWrapped(c,caption.toString(),62,881,596,138,42,0xffffd27a,true);
        p.setColor(0xff385266);c.drawRoundRect(42,1124,678,1132,4,4,p);
        p.setColor(0xff36dfc0);c.drawRoundRect(42,1124,42+636*Math.max(0,Math.min(1,total)),1132,4,4,p);
        return b;
    }
    private static void drawWrapped(Canvas c,String text,int x,int y,int width,int height,int size,int color,boolean bold){
        TextPaint p=new TextPaint(Paint.ANTI_ALIAS_FLAG);p.setColor(color);p.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
        StaticLayout layout=null;for(int n=size;n>=18;n-=2){p.setTextSize(n);layout=StaticLayout.Builder.obtain(text,0,text.length(),p,width).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).setLineSpacing(3,1.05f).build();if(layout.getHeight()<=height)break;}
        c.save();c.clipRect(x,y,x+width,y+height);c.translate(x,y);if(layout!=null)layout.draw(c);c.restore();
    }
    private static final class Drain {
        final MediaCodec codec;final MediaMuxer mux;final MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();int track=-1;boolean started=false,ended=false;
        Drain(MediaCodec c,File file)throws IOException{codec=c;mux=new MediaMuxer(file.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);}
        void drain(long timeout)throws IOException{
            for(;;){int i=codec.dequeueOutputBuffer(info,timeout);if(i==MediaCodec.INFO_TRY_AGAIN_LATER)return;
                if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){if(started)throw new IOException("Encoder format changed twice");track=mux.addTrack(codec.getOutputFormat());mux.start();started=true;continue;}
                if(i<0)continue;ByteBuffer b=codec.getOutputBuffer(i);
                if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){if(!started||b==null)throw new IOException("Missing encoder output");b.position(info.offset);b.limit(info.offset+info.size);mux.writeSampleData(track,b,info);}
                boolean eos=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;codec.releaseOutputBuffer(i,false);if(eos){ended=true;return;}timeout=0;
            }
        }
        int input(AtomicBoolean cancel)throws Exception{long deadline=System.nanoTime()+30_000_000_000L;while(System.nanoTime()<deadline){check(cancel);drain(0);int i=codec.dequeueInputBuffer(10000);if(i>=0)return i;}throw new IOException("Encoder input timed out");}
        void finish(AtomicBoolean cancel)throws Exception{long deadline=System.nanoTime()+30_000_000_000L;while(!ended){check(cancel);drain(10000);if(System.nanoTime()>deadline)throw new IOException("Encoder output timed out");}}
        void close(){try{if(started)mux.stop();}finally{mux.release();}}
    }
    private static void encodeAudio(byte[] pcm,int rate,int channels,File file,AtomicBoolean cancel)throws Exception{
        MediaFormat f=MediaFormat.createAudioFormat("audio/mp4a-latm",rate,channels);f.setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC);f.setInteger(MediaFormat.KEY_BIT_RATE,96000);f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,16384);
        MediaCodec codec=MediaCodec.createEncoderByType("audio/mp4a-latm");Drain d=null;
        try{codec.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);codec.start();d=new Drain(codec,file);int pos=0,align=channels*2;
            while(pos<pcm.length){int i=d.input(cancel);ByteBuffer b=codec.getInputBuffer(i);if(b==null)throw new IOException("AAC input unavailable");b.clear();int n=Math.min(b.remaining(),pcm.length-pos);n-=n%align;if(n==0)throw new IOException("AAC buffer too small");b.put(pcm,pos,n);codec.queueInputBuffer(i,0,n,(pos/align)*1000000L/rate,0);pos+=n;}
            int i=d.input(cancel);codec.queueInputBuffer(i,0,0,(pos/align)*1000000L/rate,MediaCodec.BUFFER_FLAG_END_OF_STREAM);d.finish(cancel);
        }finally{try{if(d!=null)d.close();}finally{try{codec.stop();}catch(Exception ignored){}codec.release();}}
    }
    private static byte[] yuv(Bitmap b,int w,int h){
        int[] px=new int[w*h];b.getPixels(px,0,w,0,0,w,h);byte[] yuv=new byte[w*h*3/2];int area=w*h,u=area,v=area+area/4;
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){int rgb=px[y*w+x],r=(rgb>>16)&255,g=(rgb>>8)&255,bl=rgb&255;yuv[y*w+x]=(byte)Math.max(16,Math.min(235,((66*r+129*g+25*bl+128)>>8)+16));if((x&1)==0&&(y&1)==0){yuv[u++]=(byte)Math.max(16,Math.min(240,((-38*r-74*g+112*bl+128)>>8)+128));yuv[v++]=(byte)Math.max(16,Math.min(240,((112*r-94*g-18*bl+128)>>8)+128));}}
        return yuv;
    }
    private static void plane(Image.Plane plane,byte[] data,int offset,int width,int height)throws IOException{
        ByteBuffer dst=plane.getBuffer();int base=dst.position(),row=plane.getRowStride(),pixel=plane.getPixelStride();
        if(pixel==1){for(int y=0;y<height;y++){dst.position(base+y*row);dst.put(data,offset+y*width,width);}}
        else for(int y=0;y<height;y++)for(int x=0;x<width;x++)dst.put(base+y*row+x*pixel,data[offset+y*width+x]);
    }
    private static void encodeVideo(String title,List<String> lines,List<File> imgs,long[] start,int rate,int w,int h,int fps,File file,AtomicBoolean cancel,Progress p)throws Exception{
        MediaFormat f=MediaFormat.createVideoFormat("video/avc",w,h);f.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);f.setInteger(MediaFormat.KEY_BIT_RATE,w==1080?6000000:2500000);f.setInteger(MediaFormat.KEY_FRAME_RATE,fps);f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,2);
        MediaCodec codec=MediaCodec.createEncoderByType("video/avc");Drain d=null;
        try{codec.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);codec.start();d=new Drain(codec,file);
            long frames=(start[start.length-1]*fps+rate-1)/rate,frame=0;int scene=0,area=w*h;Bitmap image=null;int previous=-1;
            try{for(;frame<frames;frame++){check(cancel);long sample=frame*rate/fps;
                while(scene+1<lines.size()&&sample>=start[scene+1])scene++;
                if(previous!=scene){if(image!=null)image.recycle();image=imgs.isEmpty()?null:BitmapFactory.decodeFile(imgs.get(scene%imgs.size()).getAbsolutePath());previous=scene;p.update("Rendering scene "+(scene+1)+" / "+lines.size());}
                float progress=Math.min(0.999f,(float)(sample-start[scene])/Math.max(1,start[scene+1]-start[scene]));
                Bitmap b=drawFrame(title,lines.get(scene),scene,lines.size(),w,h,image,progress,(float)frame/Math.max(1,frames-1));byte[] base=yuv(b,w,h);b.recycle();
                int i=d.input(cancel);Image im=codec.getInputImage(i);if(im==null)throw new IOException("Device encoder does not expose flexible YUV input images");Image.Plane[] ps=im.getPlanes();if(ps.length!=3)throw new IOException("Unsupported encoder input format");plane(ps[0],base,0,w,h);plane(ps[1],base,area,w/2,h/2);plane(ps[2],base,area+area/4,w/2,h/2);codec.queueInputBuffer(i,0,area*3/2,frame*1000000L/fps,0);
            }}finally{if(image!=null)image.recycle();}
            int i=d.input(cancel);codec.queueInputBuffer(i,0,0,frame*1000000L/fps,MediaCodec.BUFFER_FLAG_END_OF_STREAM);d.finish(cancel);
        }finally{try{if(d!=null)d.close();}finally{try{codec.stop();}catch(Exception ignored){}codec.release();}}
    }
    private static void mux(File video,File audio,File out,AtomicBoolean cancel)throws Exception{
        MediaExtractor v=new MediaExtractor(),a=new MediaExtractor();MediaMuxer m=null;boolean started=false;
        try{v.setDataSource(video.getAbsolutePath());a.setDataSource(audio.getAbsolutePath());v.selectTrack(0);a.selectTrack(0);m=new MediaMuxer(out.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);int vt=m.addTrack(v.getTrackFormat(0)),at=m.addTrack(a.getTrackFormat(0));m.start();started=true;
            ByteBuffer buf=ByteBuffer.allocate(4*1024*1024);MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            while(v.getSampleTime()>=0||a.getSampleTime()>=0){check(cancel);boolean useVideo=a.getSampleTime()<0||(v.getSampleTime()>=0&&v.getSampleTime()<=a.getSampleTime());MediaExtractor ex=useVideo?v:a;buf.clear();int n=ex.readSampleData(buf,0);if(n<0)throw new IOException("Truncated encoded track");info.set(0,n,ex.getSampleTime(),(ex.getSampleFlags()&MediaExtractor.SAMPLE_FLAG_SYNC)!=0?MediaCodec.BUFFER_FLAG_KEY_FRAME:0);m.writeSampleData(useVideo?vt:at,buf,info);ex.advance();}
        }finally{v.release();a.release();if(m!=null){try{if(started)m.stop();}finally{m.release();}}}
    }
}
