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
import android.provider.Settings;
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
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class MainActivity extends Activity {

    private WebView web;
    private TextToSpeech tts;
    private SpeechRecognizer recognizer;
    private boolean ttsReady = false;
    private boolean listening = false;
    private boolean pendingAssist = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        pendingAssist = Intent.ACTION_ASSIST.equals(getIntent().getAction());
        if (pendingAssist) {
            wakeScreen();
        }
        getWindow().setStatusBarColor(0xFF02060A);
        getWindow().setNavigationBarColor(0xFF02060A);

        web = new WebView(this);
        web.setBackgroundColor(0xFF02060A);
        setContentView(web);

        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setBlockNetworkLoads(true);

        web.addJavascriptInterface(new Bridge(), "Native");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if (pendingAssist) {
                    pendingAssist = false;
                    startListening();
                }
            }
        });

        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                ttsReady = (status == TextToSpeech.SUCCESS);
            }
        });

        web.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (Intent.ACTION_ASSIST.equals(intent.getAction())) {
            wakeScreen();
            startListening();
        }
    }

    @Override
    public void onBackPressed() {
    }

    private void notice(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    private void runJs(final String code) {
        web.post(new Runnable() {
            @Override
            public void run() {
                web.evaluateJavascript(code, null);
            }
        });
    }

    private void wakeScreen() {
        setShowWhenLocked(true);
        setTurnScreenOn(true);
    }

    private void startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 7);
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            notice("No speech recognizer found. Install or update the Google app.");
            return;
        }
        if (listening) {
            return;
        }
        if (ttsReady) {
            tts.stop();
        }
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) { }
                @Override public void onBeginningOfSpeech() { }
                @Override public void onRmsChanged(float rmsdB) { }
                @Override public void onBufferReceived(byte[] buffer) { }
                @Override public void onEndOfSpeech() { }
                @Override public void onEvent(int eventType, Bundle params) { }

                @Override
                public void onError(int error) {
                    listening = false;
                    runJs("jarvisVoice('')");
                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        notice("Microphone permission is needed.");
                    }
                }

                @Override
                public void onResults(Bundle results) {
                    listening = false;
                    ArrayList<String> list = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    String spoken = "";
                    if (list != null && !list.isEmpty()) {
                        spoken = list.get(0);
                    }
                    runJs("jarvisVoice(" + JSONObject.quote(spoken) + ")");
                }

                @Override
                public void onPartialResults(Bundle partialResults) {
                    ArrayList<String> list = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (list != null && !list.isEmpty()) {
                        runJs("jarvisPartial(" + JSONObject.quote(list.get(0)) + ")");
                    }
                }
            });
        }
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN");
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        listening = true;
        runJs("jarvisState('listen')");
        recognizer.startListening(intent);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
                boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (requestCode == 7) {
            if (granted) {
                startListening();
            } else {
                notice("Microphone permission denied.");
            }
        } else if (requestCode == 8) {
            if (granted) {
                callEmergency();
            } else {
                notice("Call permission denied.");
            }
        }
    }

    private List<ResolveInfo> launchables() {
        final PackageManager pm = getPackageManager();
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(intent, 0);
        Collections.sort(list, new Comparator<ResolveInfo>() {
            @Override
            public int compare(ResolveInfo first, ResolveInfo second) {
                return first.loadLabel(pm).toString().compareToIgnoreCase(second.loadLabel(pm).toString());
            }
        });
        return list;
    }

    private void launchPackage(String packageName) {
        Intent intent = getPackageManager().getLaunchIntentForPackage(packageName);
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        }
    }

    private void openSettingsScreen(String action) {
        try {
            startActivity(new Intent(action));
        } catch (Exception ex) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void unlockPhone() {
        KeyguardManager manager = (KeyguardManager) getSystemService(Context_KEYGUARD());
        if (!manager.isKeyguardLocked()) {
            runJs("jarvisSay('Already unlocked')");
            return;
        }
        manager.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
            @Override
            public void onDismissSucceeded() {
                runJs("jarvisSay('Unlocked')");
            }

            @Override
            public void onDismissCancelled() {
                runJs("jarvisSay('Unlock cancelled')");
            }

            @Override
            public void onDismissError() {
                runJs("jarvisSay('Could not unlock')");
            }
        });
    }

    private String Context_KEYGUARD() {
        return KEYGUARD_SERVICE;
    }

    private String emergencyNumber() {
        return getSharedPreferences("jarvis", MODE_PRIVATE).getString("em", "");
    }

    private void callEmergency() {
        String number = emergencyNumber();
        if (number.isEmpty()) {
            notice("Set an emergency number first.");
            return;
        }
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CALL_PHONE}, 8);
            return;
        }
        startActivity(new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + number)));
    }

    public class Bridge {

        @JavascriptInterface
        public void listen() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    startListening();
                }
            });
        }

        @JavascriptInterface
        public void say(final String text) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (ttsReady) {
                        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis");
                    }
                }
            });
        }

        @JavascriptInterface
        public void open(final String url) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Uri uri = Uri.parse(url);
                    if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
                        return;
                    }
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (ActivityNotFoundException ex) {
                        notice("No app can open this link.");
                    }
                }
            });
        }

        @JavascriptInterface
        public String apps() {
            JSONArray array = new JSONArray();
            PackageManager pm = getPackageManager();
            try {
                for (ResolveInfo info : launchables()) {
                    JSONObject obj = new JSONObject();
                    obj.put("n", info.loadLabel(pm).toString());
                    obj.put("p", info.activityInfo.packageName);
                    array.put(obj);
                }
            } catch (Exception ex) {
            }
            return array.toString();
        }

        @JavascriptInterface
        public void launch(final String packageName) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    launchPackage(packageName);
                }
            });
        }

        @JavascriptInterface
        public boolean openByName(String query) {
            String q = query.toLowerCase().trim();
            if (q.isEmpty()) {
                return false;
            }
            PackageManager pm = getPackageManager();
            String found = null;
            for (ResolveInfo info : launchables()) {
                if (info.loadLabel(pm).toString().toLowerCase().equals(q)) {
                    found = info.activityInfo.packageName;
                    break;
                }
            }
            if (found == null) {
                for (ResolveInfo info : launchables()) {
                    if (info.loadLabel(pm).toString().toLowerCase().contains(q)) {
                        found = info.activityInfo.packageName;
                        break;
                    }
                }
            }
            if (found == null) {
                return false;
            }
            final String target = found;
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    launchPackage(target);
                }
            });
            return true;
        }

        @JavascriptInterface
        public void assistantSettings() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    openSettingsScreen(Settings.ACTION_VOICE_INPUT_SETTINGS);
                }
            });
        }

        @JavascriptInterface
        public void homeSettings() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    openSettingsScreen(Settings.ACTION_HOME_SETTINGS);
                }
            });
        }

        @JavascriptInterface
        public void unlock() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    unlockPhone();
                }
            });
        }

        @JavascriptInterface
        public void setEmergency(String number) {
            String clean = number.replaceAll("[^+0-9]", "");
            getSharedPreferences("jarvis", MODE_PRIVATE).edit().putString("em", clean).apply();
        }

        @JavascriptInterface
        public void emergencyCall() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    callEmergency();
                }
            });
        }
    }

    @Override
    protected void onDestroy() {
        if (recognizer != null) {
            recognizer.destroy();
        }
        if (tts != null) {
            tts.shutdown();
        }
        if (web != null) {
            web.removeJavascriptInterface("Native");
            web.destroy();
        }
        super.onDestroy();
    }
}