package com.knowledgeuniverse.videostudio;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class MainActivity extends Activity {
    private static final String SHERPA="com.k2fsa.sherpa.onnx.tts.engine", DREAM="io.github.xororz.localdream";
    private static final int IMPORT=40, EXPORT=41;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean cancel=new AtomicBoolean();
    private final ArrayList<File> pictures=new ArrayList<>();
    private final ArrayList<Button> actions=new ArrayList<>();
    private EditText title,script,prompt; private TextView status,voiceStatus,imageStatus; private ImageView preview;
    private TextToSpeech tts; private Voice voice; private boolean busy=false; private File exportFile;
    private LinearLayout content;
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private TextView label(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(0xffeef4ff);return t;}
    private Button button(String s,View.OnClickListener l){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setMinHeight(dp(48));b.setOnClickListener(l);content.addView(b);actions.add(b);return b;}
    private EditText edit(String value,int lines){EditText e=new EditText(this);e.setTextColor(0xffeef4ff);e.setText(value);e.setMinLines(lines);e.setGravity(android.view.Gravity.TOP);content.addView(e);return e;}
    private void message(String s){ui.post(()->{if(!isFinishing())status.setText(s);});}
    private File out(String name){return new File(getFilesDir(),name);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);getWindow().setStatusBarColor(0xff0b1727);
        ScrollView scroll=new ScrollView(this);content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(18),dp(20),dp(18),dp(24));content.setBackgroundColor(0xff0b1727);scroll.addView(content);setContentView(scroll);
        TextView brand=label("KNOWLEDGE UNIVERSE • OFFLINE",13);brand.setTextColor(0xff34d399);content.addView(brand);
        content.addView(label("Instagram Reels Creator",30));content.addView(label("Create vertical narrated reels from a topic, script and photos. Works locally after voice setup.",15));
        content.addView(label("1 / Neural voice",20));voiceStatus=label("Kokoro / Sherpa engine not connected",14);content.addView(voiceStatus);
        button("Get open-source Kokoro engine",v->link("https://k2-fsa.github.io/sherpa/onnx/tts/apk-engine.html"));
        button("Connect Sherpa-ONNX voice",v->connectVoice());
        button("Choose installed voice",v->chooseVoice());
        content.addView(label("2 / Prompt and scenes",20));
        content.addView(label("Topic or prompt (or paste source facts)",14));prompt=edit("AUTOSAR cybersecurity",2);
        button("Create editable reel outline",v->makeOutline());
        content.addView(label("Title",14));
        title=edit(getPreferences(MODE_PRIVATE).getString("title","AUTOSAR cybersecurity"),1);
        content.addView(label("Narration — one scene per line",14));
        script=edit(getPreferences(MODE_PRIVATE).getString("script","Hardware in the loop connects a real electronic control unit to a simulated vehicle.\nThe simulator sends sensor signals and receives controller commands.\nEngineers measure the response and compare it with requirements."),5);
        content.addView(label("3 / Offline images",20));imageStatus=label("No images — animated text cards will be used.",14);content.addView(imageStatus);
        button("Get Local Dream (Stable Diffusion)",v->link("https://github.com/xororz/local-dream/releases"));
        button("Open installed Local Dream",v->{Intent i=getPackageManager().getLaunchIntentForPackage(DREAM);if(i==null)message("Install Local Dream and its compatible model first.");else startActivity(i);});
        button("Import scene images (in order)",v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);startActivityForResult(i,IMPORT);});
        button("Clear imported images",v->{for(File f:pictures)f.delete();pictures.clear();updateImages();});
        preview=new ImageView(this);preview.setAdjustViewBounds(true);content.addView(preview,new LinearLayout.LayoutParams(-1,dp(320)));
        button("Generate scene PNG preview",v->makePreview());
        content.addView(label("4 / Local audio & video export",20));
        button("Generate neural narration (WAV)",v->generate(false,false));
        button("Generate 720 × 1280 reel",v->generate(true,false));
        button("Generate 1080 × 1920 reel",v->generate(true,true));
        button("Save WAV",v->save(out("narration.wav"),"audio/wav"));
        button("Save reel MP4",v->save(out("video.mp4"),"video/mp4"));
        button("Save subtitles",v->save(out("subtitles.srt"),"application/x-subrip"));
        button("Save preview image",v->save(out("preview.png"),"image/png"));
        Button stop=button("Cancel generation",v->{cancel.set(true);if(tts!=null)tts.stop();message("Cancelling…");});actions.remove(stop);
        status=label("Ready. Voice and image models require a one-time setup. Keep the screen on while rendering.",15);content.addView(status);
        File[] existing=getFilesDir().listFiles((dir,n)->n.startsWith("scene-image-")&&n.endsWith(".jpg"));if(existing!=null){Arrays.sort(existing,Comparator.comparing(File::getName));pictures.addAll(Arrays.asList(existing));}updateImages();
    }
    private void link(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception ex){message("No browser installed.");}}
    private void updateImages(){imageStatus.setText(pictures.isEmpty()?"No imported images — generated title cards will be used.":pictures.size()+" local scene images (reused in order if necessary).");}
    private void connectVoice(){
        if(tts!=null){tts.shutdown();tts=null;voice=null;}voiceStatus.setText("Connecting…");
        try{getPackageManager().getPackageInfo(SHERPA,0);}catch(Exception e){voiceStatus.setText("Install the official Sherpa-ONNX TTS engine APK with Kokoro first.");return;}
        tts=new TextToSpeech(this,result->ui.post(()->{
            if(result!=TextToSpeech.SUCCESS||tts==null){voiceStatus.setText("Voice initialization failed. Open the Sherpa engine and check its model.");return;}
            chooseVoice();
        }),SHERPA);
    }
    private void chooseVoice(){
        if(tts==null){message("Connect the Sherpa engine first.");return;}
        try{
            Set<Voice> set=tts.getVoices();ArrayList<Voice> local=new ArrayList<>();
            if(set!=null)for(Voice v:set)if(!v.isNetworkConnectionRequired())local.add(v);
            local.sort(Comparator.comparing(Voice::getName));
            if(local.isEmpty()){message("No installed offline voices found. Configure a model in Sherpa first.");return;}
            String[] names=new String[local.size()];for(int i=0;i<names.length;i++)names[i]=local.get(i).getName()+" ("+local.get(i).getLocale()+")";
            new AlertDialog.Builder(this).setTitle("Select offline voice").setItems(names,(d,i)->{
                Voice selected=local.get(i);if(tts.setVoice(selected)!=TextToSpeech.SUCCESS){message("Voice selection failed.");return;}
                voice=selected;voiceStatus.setText("Offline voice: "+selected.getName());message("Voice selected. Speed 0.96; no pitch shifting.");
            }).show();
        }catch(Exception e){message("Voice selection failed: "+e.getMessage());}
    }
    private void makeOutline(){
        String input=prompt.getText().toString().trim();if(input.isEmpty()){message("Enter a topic or source text first.");return;}
        String topic=input.split("[\\r\\n]")[0].trim();if(topic.length()>80)topic=topic.substring(0,80);title.setText(topic);
        ArrayList<String> lines=new ArrayList<>();
        if(input.contains("\n")||input.length()>160){
            for(String part:input.split("(?<=[.!?])\\s+|[\\r\\n]+")){
                String line=part.trim();while(line.length()>220){int end=line.lastIndexOf(' ',220);if(end<1)end=220;lines.add(line.substring(0,end));line=line.substring(end).trim();}if(!line.isEmpty())lines.add(line);if(lines.size()>=20)break;
            }
        }else{
            lines.add("What should you know about "+topic+"?");
            lines.add("First, understand the problem and why it matters.");
            lines.add("Next, identify the main components and how they interact.");
            lines.add("Use a practical example to connect the concepts.");
            lines.add("Finally, check the result and remember the key lesson.");
        }
        script.setText(String.join("\n",lines));message("Editable outline created. Add and verify topic-specific facts before rendering. This is a local template, not an AI language model.");
    }
    private List<String> scenes(){
        ArrayList<String> list=new ArrayList<>();for(String line:script.getText().toString().split("\\r?\\n")){line=line.trim();if(!line.isEmpty()){if(line.length()>240)throw new IllegalArgumentException("Each scene must be at most 240 characters; split long lines.");list.add(line);}}
        if(list.isEmpty()||list.size()>60)throw new IllegalArgumentException("Enter between 1 and 60 narration lines.");
        return list;
    }
    private void makePreview(){
        try{List<String> lines=scenes();Bitmap b=OfflineRenderer.card(title.getText().toString(),lines.get(0),0,lines.size(),720,1280,pictures.isEmpty()?null:pictures.get(0));try(FileOutputStream f=new FileOutputStream(out("preview.png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}preview.setImageBitmap(b);message("Scene preview generated locally.");}catch(Exception e){message(e.getMessage());}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null)return;
        if(request==IMPORT){
            ArrayList<Uri> uris=new ArrayList<>();if(data.getClipData()!=null){for(int i=0;i<data.getClipData().getItemCount();i++)uris.add(data.getClipData().getItemAt(i).getUri());}else if(data.getData()!=null)uris.add(data.getData());
            for(Uri uri:uris){if(pictures.size()>=60)break;try{
                BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,o);}
                o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>2048)o.inSampleSize*=2;o.inJustDecodeBounds=false;
                Bitmap b;try(InputStream in=getContentResolver().openInputStream(uri)){b=BitmapFactory.decodeStream(in,null,o);}if(b==null)throw new IOException("Unsupported image");
                File target=new File(getFilesDir(),String.format(Locale.US,"scene-image-%03d.jpg",pictures.size()));try(FileOutputStream f=new FileOutputStream(target)){if(!b.compress(Bitmap.CompressFormat.JPEG,92,f))throw new IOException("Image encoding failed");}finally{b.recycle();}pictures.add(target);
            }catch(Exception e){message("Image import failed: "+e.getMessage());}}
            updateImages();
        }else if(request==EXPORT&&data.getData()!=null&&exportFile!=null){try(InputStream in=new FileInputStream(exportFile);OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IOException("Cannot open destination");byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);message("Saved "+exportFile.getName());}catch(Exception e){message("Save failed: "+e.getMessage());}}
    }
    private void save(File f,String mime){if(!f.isFile()||f.length()==0){message("Generate this file first.");return;}exportFile=f;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(mime);i.putExtra(Intent.EXTRA_TITLE,f.getName());startActivityForResult(i,EXPORT);}
    private void setBusy(boolean value){busy=value;for(Button b:actions)b.setEnabled(!value);title.setEnabled(!value);script.setEnabled(!value);prompt.setEnabled(!value);if(value)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
    private void generate(boolean video,boolean hd){
        if(busy)return;if(tts==null||voice==null||voice.isNetworkConnectionRequired()){message("Select a local Sherpa voice first. No robotic or cloud fallback.");return;}
        final List<String> lines;try{lines=scenes();}catch(Exception e){message(e.getMessage());return;}
        final String name=title.getText().toString().trim();if(name.isEmpty()||name.length()>80){message("Title must have 1–80 characters.");return;}
        final List<File> imgs=new ArrayList<>(pictures);getPreferences(MODE_PRIVATE).edit().putString("title",name).putString("script",script.getText().toString()).apply();
        cancel.set(false);setBusy(true);worker.submit(()->{
            File temp=out("work-"+System.nanoTime());try{
                if(!temp.mkdir())throw new IOException("Cannot create work directory");
                ArrayList<OfflineRenderer.Pcm> audio=new ArrayList<>();
                tts.setSpeechRate(0.96f);
                for(int i=0;i<lines.size();i++){if(cancel.get())throw new IOException("Cancelled");message("Synthesizing scene "+(i+1)+" / "+lines.size());
                    File wav=new File(temp,"line-"+i+".wav");CountDownLatch done=new CountDownLatch(1);AtomicBoolean ok=new AtomicBoolean(false);String id="scene-"+i;
                    tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                        @Override public void onStart(String u){}
                        @Override public void onDone(String u){if(id.equals(u)){ok.set(true);done.countDown();}}
                        @Override public void onError(String u){if(id.equals(u))done.countDown();}
                        @Override public void onStop(String u,boolean interrupted){if(id.equals(u))done.countDown();}
                    });
                    if(tts.synthesizeToFile(lines.get(i),new Bundle(),wav,id)!=TextToSpeech.SUCCESS)throw new IOException("TTS request rejected");
                    long deadline=System.nanoTime()+TimeUnit.MINUTES.toNanos(3);
                    while(!done.await(250,TimeUnit.MILLISECONDS)){if(cancel.get()||System.nanoTime()>deadline){tts.stop();throw new IOException("Voice generation cancelled or timed out");}}
                    if(!ok.get())throw new IOException("Voice engine failed at scene "+(i+1));
                    audio.add(OfflineRenderer.readWav(wav));
                }
                OfflineRenderer.render(name,lines,imgs,audio,temp,video,hd,cancel,this::message);
                publish(new File(temp,"narration.wav"),out("narration.wav"));publish(new File(temp,"subtitles.srt"),out("subtitles.srt"));
                if(video)publish(new File(temp,"video.mp4"),out("video.mp4"));
                else out("video.mp4").delete();
                message(video?"Video and audio generated locally. Use Save MP4 / WAV / subtitles.":"Neural narration generated. Use Save WAV.");
            }catch(Exception e){message("Generation failed: "+e.getMessage());}finally{File[] fs=temp.listFiles();if(fs!=null)for(File f:fs)f.delete();temp.delete();ui.post(()->{if(!isFinishing())setBusy(false);});}
        });
    }
    private static void publish(File source,File target)throws IOException{if(!source.isFile()||source.length()==0)throw new IOException("Missing output "+source.getName());if(!source.renameTo(target)){try(InputStream in=new FileInputStream(source);OutputStream out=new FileOutputStream(target)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}}}
    @Override protected void onDestroy(){cancel.set(true);worker.shutdownNow();if(tts!=null){tts.stop();tts.shutdown();}super.onDestroy();}
}
