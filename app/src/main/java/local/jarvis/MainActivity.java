package local.jarvis;
import android.app.KeyguardManager;
import android.Manifest; import android.app.Activity; import android.content.*; import android.content.pm.*; import android.net.Uri; import android.os.Bundle; import android.speech.*; import android.speech.tts.TextToSpeech; import android.view.View; import android.webkit.*; import android.widget.Toast; import org.json.*; import java.util.*;

public class MainActivity extends Activity {
 WebView web; TextToSpeech tts; SpeechRecognizer sr; boolean ttsReady, listening, pendingAssist;

 @Override public void onCreate(Bundle b) {
  super.onCreate(b);
  pendingAssist = Intent.ACTION_ASSIST.equals(getIntent().getAction()); if (pendingAssist) wake();
  getWindow().setStatusBarColor(0xFF02060A); getWindow().setNavigationBarColor(0xFF02060A);
  web = new WebView(this); web.setBackgroundColor(0xFF02060A); setContentView(web);
  WebSettings s = web.getSettings(); s.setJavaScriptEnabled(true); s.setAllowFileAccess(false); s.setAllowContentAccess(false); s.setBlockNetworkLoads(true);
  web.addJavascriptInterface(new Bridge(), "Native");
  web.setWebViewClient(new WebViewClient() {
   @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) { return true; }
   @Override public void onPageFinished(WebView w, String u) { if (pendingAssist) { pendingAssist = false; startListening(); } }
  });
  tts = new TextToSpeech(this, st -> ttsReady = (st == TextToSpeech.SUCCESS));
  web.loadUrl("file:///android_asset/index.html");
 }

 @Override protected void onNewIntent(Intent i) {
  super.onNewIntent(i); setIntent(i);
  if (Intent.ACTION_ASSIST.equals(i.getAction())) { wake(); startListening(); }
 @Override public void onBackPressed() { }

 void notice(String t) { Toast.makeText(this, t, Toast.LENGTH_LONG).show(); }
 void js(String code) { web.post(() -> web.evaluateJavascript(code, null)); }

 void startListening() {
  if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
   requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 7); return;
  }
  if (!SpeechRecognizer.isRecognitionAvailable(this)) { notice("No speech recognizer found. Install or update the Google app."); return; }
  if (listening) return;
  if (ttsReady) tts.stop();
  if (sr == null) {
   sr = SpeechRecognizer.createSpeechRecognizer(this);
   sr.setRecognitionListener(new RecognitionListener() {
    public void onReadyForSpeech(Bundle p) {}
    public void onBeginningOfSpeech() {}
    public void onRmsChanged(float v) {}
    public void onBufferReceived(byte[] b) {}
    public void onEndOfSpeech() {}
    public void onEvent(int t, Bundle p) {}
    public void onError(int e) {
     listening = false; js("jarvisVoice('')");
     if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) notice("Microphone permission is needed.");
    }
    public void onResults(Bundle r) {
     listening = false;
     ArrayList<String> l = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
     js("jarvisVoice(" + JSONObject.quote(l != null && !l.isEmpty() ? l.get(0) : "") + ")");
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
  listening = true; js("jarvisState('listen')");
  sr.startListening(i);
 }

 @Override public void onRequestPermissionsResult(int code, String[] p, int[] g) {
  super.onRequestPermissionsResult(code, p, g);
   if (code == 8 && g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) callEmergency();
 List<ResolveInfo> launchables() {
  final PackageManager pm = getPackageManager();
  Intent i = new Intent(Intent.ACTION_MAIN); i.addCategory(Intent.CATEGORY_LAUNCHER);
  List<ResolveInfo> l = pm.queryIntentActivities(i, 0);
  Collections.sort(l, (a, c) -> a.loadLabel(pm).toString().compareToIgnoreCase(c.loadLabel(pm).toString()));
  return l;
 }

 void launchPkg(String pkg) {
  Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
  if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); }
 }

 void openSettings(String action) {
  try { startActivity(new Intent(action)); }
  catch (Exception e) { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); }
 }
 void wake() { setShowWhenLocked(true); setTurnScreenOn(true); }

 void unlock() {
  KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
  if (!km.isKeyguardLocked()) { js("jarvisSay('Already unlocked')"); return; }
  km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
   @Override public void onDismissSucceeded() { js("jarvisSay('Unlocked')"); }
   @Override public void onDismissCancelled() { js("jarvisSay('Unlock cancelled')"); }
   @Override public void onDismissError() { js("jarvisSay('Could not unlock')"); }
  });
 }

 String emergencyNumber() { return getSharedPreferences("jarvis", MODE_PRIVATE).getString("em", ""); }

 void callEmergency() {
  String n = emergencyNumber();
  if (n.isEmpty()) { notice("Set an emergency number first."); return; }
  if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
   requestPermissions(new String[]{Manifest.permission.CALL_PHONE}, 8); return;
  }
  startActivity(new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + n)));
 }
 public class Bridge {  @JavascriptInterface public void unlock() { runOnUiThread(() -> MainActivity.this.unlock()); }
  @JavascriptInterface public void setEmergency(String n) { getSharedPreferences("jarvis", MODE_PRIVATE).edit().putString("em", n.replaceAll("[^+0-9]", "")).apply(); }
  @JavascriptInterface public void emergencyCall() { runOnUiThread(() -> callEmergency()); }
  @JavascriptInterface public void listen() { runOnUiThread(() -> startListening()); }
  @JavascriptInterface public void say(String t) { runOnUiThread(() -> { if (ttsReady) tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "jarvis"); }); }
  @JavascriptInterface public void open(String url) {
   runOnUiThread(() -> {
    Uri u = Uri.parse(url);
    if (!"https".equals(u.getScheme()) || u.getHost() == null || u.getUserInfo() != null) return;
    try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (ActivityNotFoundException e) { notice("No app can open this link."); }
   });
  }
  @JavascriptInterface public String apps() {
   JSONArray a = new JSONArray(); PackageManager pm = getPackageManager();
   try { for (ResolveInfo r : launchables()) { JSONObject o = new JSONObject(); o.put("n", r.loadLabel(pm).toString()); o.put("p", r.activityInfo.packageName); a.put(o); } } catch (JSONException e) {}
   return a.toString();
  }
  @JavascriptInterface public void launch(String pkg) { runOnUiThread(() -> launchPkg(pkg)); }
  @JavascriptInterface public boolean openByName(String q) {
   q = q.toLowerCase().trim(); if (q.isEmpty()) return false;
   PackageManager pm = getPackageManager(); String found = null;
   for (ResolveInfo r : launchables()) if (r.loadLabel(pm).toString().toLowerCase().equals(q)) { found = r.activityInfo.packageName; break; }
   if (found == null) for (ResolveInfo r : launchables()) if (r.loadLabel(pm).toString().toLowerCase().contains(q)) { found = r.activityInfo.packageName; break; }
   if (found == null) return false;
   final String pkg = found; runOnUiThread(() -> launchPkg(pkg)); return true;
  }
  @JavascriptInterface public void assistantSettings() { runOnUiThread(() -> openSettings(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS)); }
  @JavascriptInterface public void homeSettings() { runOnUiThread(() -> openSettings(android.provider.Settings.ACTION_HOME_SETTINGS)); }
 }

 @Override protected void onDestroy() {
  if (sr != null) sr.destroy();
  if (tts != null) tts.shutdown();
  if (web != null) { web.removeJavascriptInterface("Native"); web.destroy(); }
  super.onDestroy();
 }
}