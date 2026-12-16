package com.knowledgeuniverse.videostudio;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.view.View;
import android.webkit.*;
import android.widget.*;

public final class MainActivity extends Activity {
    private WebView browser;
    private LinearLayout root, home;
    private EditText serverInput;
    private ProgressBar progress;
    private Uri server;
    private final int navy=Color.rgb(11,23,39), white=Color.rgb(241,246,252), teal=Color.rgb(52,211,153);
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextColor(white);t.setTextSize(size);return t;}
    private Button button(String s, View.OnClickListener click){Button b=new Button(this);b.setText(s);b.setMinHeight(dp(48));b.setAllCaps(false);b.setOnClickListener(click);return b;}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    @Override public void onCreate(Bundle state){super.onCreate(state);getWindow().setStatusBarColor(navy);getWindow().setNavigationBarColor(navy);showHome();}
    private void showHome(){
        if(browser!=null){browser.stopLoading();browser.destroy();browser=null;}
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(navy);setContentView(root);
        ScrollView scroll=new ScrollView(this);root.addView(scroll,new LinearLayout.LayoutParams(-1,-1));
        home=new LinearLayout(this);home.setOrientation(LinearLayout.VERTICAL);home.setPadding(dp(22),dp(25),dp(22),dp(25));scroll.addView(home);
        TextView brand=text("KNOWLEDGE UNIVERSE",13);brand.setTextColor(teal);home.addView(brand);
        home.addView(text("Video Studio",32));TextView intro=text("Create narrated engineering videos with Kokoro and the Colab CPU backend.",16);intro.setPadding(0,dp(8),0,dp(22));home.addView(intro);
        home.addView(text("Colab studio HTTPS link",16));
        serverInput=new EditText(this);serverInput.setTextColor(white);serverInput.setHintTextColor(Color.LTGRAY);serverInput.setHint("https://…gradio.live");serverInput.setSingleLine(true);serverInput.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);serverInput.setText(getPreferences(MODE_PRIVATE).getString("server",""));home.addView(serverInput,new LinearLayout.LayoutParams(-1,dp(56)));
        home.addView(button("Connect to video studio",v->connect()));
        home.addView(button("Open Google Colab",v->openExternal(Uri.parse("https://colab.research.google.com/"))));
        home.addView(button("Open studio in browser",v->{Uri u=validated(serverInput.getText().toString());if(u!=null)openExternal(u);}));
        TextView guide=text("START HERE\n1. Run the supplied Colab notebook on CPU.\n2. Copy its HTTPS share link above.\n3. Sign in as studio using your chosen password.\n4. Generate narration and contact sheet.\n5. Approve and render the MP4.\n\nThe phone is a client, not an offline rendering engine. Keep Colab connected. Your link may expire. No payment or API key is built in.",16);guide.setPadding(0,dp(24),0,0);home.addView(guide);
    }
    private Uri validated(String raw){try{Uri u=Uri.parse(raw.trim());if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null){toast("Enter a valid HTTPS studio link.");return null;}return u;}catch(Exception e){toast("Invalid studio link.");return null;}}
    private boolean sameOrigin(Uri u){return u!=null&&server!=null&&"https".equalsIgnoreCase(u.getScheme())&&server.getHost().equalsIgnoreCase(u.getHost())&&port(server)==port(u);}
    private int port(Uri u){return u.getPort()==-1?443:u.getPort();}
    private void connect(){server=validated(serverInput.getText().toString());if(server==null)return;getPreferences(MODE_PRIVATE).edit().putString("server",server.toString()).apply();
        root.removeAllViews();LinearLayout bar=new LinearLayout(this);bar.setOrientation(LinearLayout.HORIZONTAL);bar.setPadding(dp(6),dp(4),dp(6),dp(4));bar.addView(button("Settings",v->showHome()),new LinearLayout.LayoutParams(0,dp(52),1));bar.addView(button("Reload",v->browser.reload()),new LinearLayout.LayoutParams(0,dp(52),1));bar.addView(button("Browser",v->openExternal(server)),new LinearLayout.LayoutParams(0,dp(52),1));root.addView(bar);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);root.addView(progress,new LinearLayout.LayoutParams(-1,dp(4)));
        browser=new WebView(this);browser.setBackgroundColor(navy);root.addView(browser,new LinearLayout.LayoutParams(-1,0,1));
        WebSettings settings=browser.getSettings();settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);settings.setMediaPlaybackRequiresUserGesture(true);settings.setSupportMultipleWindows(false);settings.setSafeBrowsingEnabled(true);CookieManager.getInstance().setAcceptCookie(true);CookieManager.getInstance().setAcceptThirdPartyCookies(browser,false);
        browser.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest request){if(!request.isForMainFrame())return false;Uri u=request.getUrl();if(sameOrigin(u))return false;if("https".equalsIgnoreCase(u.getScheme()))openExternal(u);return true;}@Override public void onReceivedError(WebView v,WebResourceRequest req,WebResourceError e){if(req.isForMainFrame())toast("Studio unavailable. Check that the Colab session is still running.");}});
        browser.setWebChromeClient(new WebChromeClient(){@Override public void onProgressChanged(WebView v,int p){progress.setProgress(p);progress.setVisibility(p==100?View.GONE:View.VISIBLE);}});
        browser.setDownloadListener((url,userAgent,contentDisposition,mimetype,len)->{Uri u=Uri.parse(url);if(!sameOrigin(u)){toast("Use the Browser button to download this file.");return;}if(Build.VERSION.SDK_INT<=28&&checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},101);toast("Allow storage and tap download again.");return;}try{DownloadManager.Request r=new DownloadManager.Request(u);String name=URLUtil.guessFileName(url,contentDisposition,mimetype).replaceAll("[^a-zA-Z0-9._-]","_");if(name.length()==0)name="video_file";String cookies=CookieManager.getInstance().getCookie(url);if(cookies!=null)r.addRequestHeader("Cookie",cookies);if(userAgent!=null)r.addRequestHeader("User-Agent",userAgent);if(mimetype!=null)r.setMimeType(mimetype);r.setTitle(name).setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED).setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,name);((DownloadManager)getSystemService(DOWNLOAD_SERVICE)).enqueue(r);toast("Download started: "+name);}catch(Exception e){toast("Download failed; use browser instead.");}});
        browser.loadUrl(server.toString());
    }
    private void openExternal(Uri u){try{startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception e){toast("No browser available.");}}
    @Override public void onBackPressed(){if(browser!=null&&browser.canGoBack())browser.goBack();else if(browser!=null)showHome();else super.onBackPressed();}
    @Override protected void onDestroy(){if(browser!=null){browser.stopLoading();browser.destroy();browser=null;}super.onDestroy();}
}
