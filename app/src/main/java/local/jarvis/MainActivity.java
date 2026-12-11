package local.jarvis;
import android.app.*; import android.os.*; import android.content.*; import android.net.Uri; import android.webkit.*; import android.speech.RecognizerIntent; import android.speech.tts.TextToSpeech; import android.widget.Toast; import org.json.JSONObject; import java.util.ArrayList;
public class MainActivity extends Activity {
 WebView web; TextToSpeech tts; boolean ready, assist, listening;
 @Override public void onCreate(Bundle b){super.onCreate(b); assist=Intent.ACTION_ASSIST.equals(getIntent().getAction()); web=new WebView(this); setContentView(web); web.getSettings().setJavaScriptEnabled(true); web.getSettings().setAllowFileAccess(false); web.getSettings().setAllowContentAccess(false); web.getSettings().setBlockNetworkLoads(true); web.addJavascriptInterface(new Bridge(),"Native"); web.setWebViewClient(new WebViewClient(){ @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){return true;} @Override public void onPageFinished(WebView w,String u){if(assist){assist=false;listen();}} }); tts=new TextToSpeech(this,s->{ready=s==TextToSpeech.SUCCESS;}); web.loadUrl("file:///android_asset/index.html"); }
 void notice(String t){Toast.makeText(this,t,Toast.LENGTH_LONG).show();}
 void listen(){if(listening)return; if(ready)tts.stop(); Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH); i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM); i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"en-IN"); i.putExtra(RecognizerIntent.EXTRA_PROMPT,"Speak a Jarvis command"); try{startActivityForResult(i,42);listening=true;}catch(ActivityNotFoundException e){notice("No speech recognition app found. You can type commands instead.");}}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data); if(request!=42)return; listening=false; if(result==RESULT_OK&&data!=null){ArrayList<String> r=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);if(r!=null&&!r.isEmpty())web.evaluateJavascript("jarvisVoice("+JSONObject.quote(r.get(0))+")",null);}}
 public class Bridge {  @JavascriptInterface
  public void chooseAssistant() {
    runOnUiThread(() -> {
      try {
        startActivity(new Intent(
            android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS));
      } catch (ActivityNotFoundException e) {
        startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));
        notice("Search Settings for Assist app, then select Jarvis.");
      }
    });
  }
  @JavascriptInterface public void say(String t){runOnUiThread(()->{if(ready)tts.speak(t,TextToSpeech.QUEUE_FLUSH,null,"jarvis");});}
  @JavascriptInterface public void open(String url){runOnUiThread(()->{Uri u=Uri.parse(url);if(!"https".equals(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null)return;try{startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(ActivityNotFoundException e){notice("No app can open this link.");}});}
 }
 @Override protected void onDestroy(){if(tts!=null)tts.shutdown();if(web!=null){web.removeJavascriptInterface("Native");web.destroy();}super.onDestroy();}
}