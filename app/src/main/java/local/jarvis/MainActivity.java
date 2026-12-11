package local.jarvis;

import android.Manifest;
import android.app.Activity;
import android.app.KeyguardManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MainActivity extends Activity {
 WebView web;
 TextToSpeech tts;
 SpeechRecognizer sr;
 boolean ttsReady, listening, pendingAssist;

 @Override
 public void onCreate(Bundle b) {
  super.onCreate(b);
  pendingAssist = Intent.ACTION_ASSIST.equals(getIntent().getAction());
  if (pendingAssist) wake();
  getWindow().setStatusBarColor(0xFF02060A);
  getWindow().setNavigationBarColor(0xFF02060A);
  web = new WebView(this);
  web.setBackgroundColor(0xFF02060A);
  setContentView(web);
  WebSettings s = web.getSettings();
  s.setJavaScriptEnabled(true);
  s.setAllowFileAccess(false);
  s.setAllowContentAccess(false);
  s.setBlockNetworkLoads(true);
  web.addJavascriptInterface(new Bridge(), "Native");
  web.setWebViewClient(new WebViewClient() {
   @Override
   public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) { return true; }
   @Override
   public void onPageFinished(WebView w, String u) {
    if (pendingAssist) { pendingAssist = false; startListening(); }
   }
  });
  tts = new TextToSpeech(this, st -> ttsReady = (st == TextToSpeech.SUCCESS));
  web.loadUrl("file:///android_asset/index.html");
 }

 @Override
 protected void onNewIntent(Intent i) {
  super.onNewIntent(i);
  setIntent(i);
  if (Intent.ACTION_ASSIST.equals(i.getAction())) { wake(); startListening(); }
 }

 @Override
 public void onBackPressed() { }

 void notice(String t) { Toast.makeText(this, t, Toast.LENGTH_LONG).show(); }

 void js(String code) { web.post(() -> web.evaluateJavascript(code, null)); }

 void wake() {
  setShowWhenLocked(true);
  setTurnScreenOn(true);
 }

 void startListening() {
  if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
   requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 7);
   return;
  }
  if (!SpeechRecognizer.isRecognitionAvailable(this)) {
   notice("No speech recognizer found. Install or update the Google app.");
   return;
  }
  if (listening) return;
  if (ttsReady) tts.stop();
  if (sr == null) {
   sr = SpeechRecognizer.createSpeechRecognizer(this);
   sr.setRecognitionListener(new RecognitionListener() {
    public void onReadyForSpeech(Bundle p) { }
    public void onBeginningOfSpeech() { }
    public void onRmsChanged(float v) { }
    public void onBufferReceived(byte[] b) { }
    public void onEndOfSpeech() { }
    public void onEvent(int t, Bundle p) { }
    public void onError(int e) {
     listening = false;
     js("jarvisVoice('')");
     if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) notice("Microphone permission is needed.");
    }
    public void onResults(Bundle r) {
     listening = false;
     ArrayList<String> l = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
     String t = (l != null && !l.isEmpty()) ? l.get(0) : "";
     js("jarvisVoice(" + JSONObject.quote(t) + ")");
    }
    public void onPartialResults(Bundle r) {
     ArrayList<String> l = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
     if (l != null && !l.isEmpty()) js("jarvisPartial(" + JSONObject.quote(l.get(0)) + ")");
    }
   });
  }
  Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
  i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
  i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN");
  i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
  i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
  listening = true;
  js("jarvisState('listen')");
  sr.startListening(i);
 }

 @Override
 public void onRequestPermissionsResult(int code, String[] p, int[] g) {
  super.onRequestPermissionsResult(code, p, g);
  boolean ok = g.length > 0 && g == PackageManager.PERMISSION_GRANTED;[0]
  if (code == 7) {
   if (ok) startListening(); else notice("Microphone permission denied.");
  } else if (code == 8) {
   if (ok) callEmergency(); else notice("Call permission denied."