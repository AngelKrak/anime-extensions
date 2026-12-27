package aniyomi.lib.byseplayer;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.os.Bundle;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Collections;
import java.util.Map;

/**
 * Shows Byse's web player so the viewer can press play, which Byse asks for to verify there is a
 * person, and sends the playlist the player requests afterwards to {@link #EXTRA_REPLY_TO}. An
 * empty message means the viewer closed the window.
 *
 * <p>It runs in the extension's own process, where the Kotlin library the app provides to
 * extensions isn't available. That is why it is written in Java.
 */
public class BysePlayerActivity extends Activity {

  static final String ACTION_PLAY = "aniyomi.lib.byseplayer.PLAY";
  static final String EXTRA_URL = "url";
  static final String EXTRA_REFERER = "referer";
  static final String EXTRA_REPLY_TO = "reply_to";
  static final String KEY_PLAYLIST_URL = "playlist_url";
  static final String[] PLAYBACK_HEADERS = {"User-Agent", "Referer", "Origin"};

  private WebView player;
  private Messenger replyTo;

  @Override
  @SuppressWarnings("deprecation")
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    String url = getIntent().getStringExtra(EXTRA_URL);
    replyTo = getIntent().getParcelableExtra(EXTRA_REPLY_TO);
    if (url == null || !url.startsWith("https://") || replyTo == null) {
      finish();
      return;
    }
    player = createPlayer();
    setContentView(createLayout());
    setFinishOnTouchOutside(true);
    String referer = getIntent().getStringExtra(EXTRA_REFERER);
    player.loadUrl(
        url,
        referer == null ? Collections.emptyMap() : Collections.singletonMap("Referer", referer));
  }

  @Override
  protected void onDestroy() {
    if (player != null) player.destroy();
    reply(Bundle.EMPTY);
    super.onDestroy();
  }

  private LinearLayout createLayout() {
    DisplayMetrics screen = getResources().getDisplayMetrics();
    int width = Math.min(screen.widthPixels * 9 / 10, screen.heightPixels * 7 / 10 * 16 / 9);
    int padding = Math.round(12 * screen.density);

    TextView hint = new TextView(this);
    hint.setText("Pulsa play para que Byse compruebe que eres una persona");
    hint.setGravity(Gravity.CENTER);
    hint.setPadding(padding, padding, padding, padding);

    Button close = new Button(this, null, android.R.attr.borderlessButtonStyle);
    close.setText("Cerrar");
    close.setOnClickListener(view -> finish());

    LinearLayout header = new LinearLayout(this);
    header.setGravity(Gravity.CENTER_VERTICAL);
    header.addView(hint, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
    header.addView(close);

    LinearLayout layout = new LinearLayout(this);
    layout.setOrientation(LinearLayout.VERTICAL);
    layout.addView(
        header, new LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT));
    layout.addView(player, new LinearLayout.LayoutParams(width, width * 9 / 16));
    return layout;
  }

  @SuppressLint("SetJavaScriptEnabled")
  private WebView createPlayer() {
    WebView webView = new WebView(this);
    webView.getSettings().setJavaScriptEnabled(true);
    webView.getSettings().setDomStorageEnabled(true);
    // Without this, the ads the first tap opens would replace the player
    webView.getSettings().setSupportMultipleWindows(true);
    webView.setWebChromeClient(
        new WebChromeClient() {
          @Override
          public boolean onCreateWindow(
              WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
            return false;
          }
        });
    webView.setWebViewClient(
        new WebViewClient() {
          @Override
          public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return request.isForMainFrame();
          }

          @Override
          public WebResourceResponse shouldInterceptRequest(
              WebView view, WebResourceRequest request) {
            String path = request.getUrl().getPath();
            if (path != null && path.endsWith(".m3u8")) {
              runOnUiThread(() -> sendPlaylist(request));
            }
            return null;
          }
        });
    return webView;
  }

  private void sendPlaylist(WebResourceRequest request) {
    Bundle playlist = new Bundle();
    playlist.putString(KEY_PLAYLIST_URL, request.getUrl().toString());
    for (Map.Entry<String, String> header : request.getRequestHeaders().entrySet()) {
      for (String name : PLAYBACK_HEADERS) {
        if (name.equalsIgnoreCase(header.getKey())) playlist.putString(name, header.getValue());
      }
    }
    reply(playlist);
    finish();
  }

  private void reply(Bundle content) {
    if (replyTo == null) return;
    Message message = Message.obtain();
    message.setData(content);
    try {
      replyTo.send(message);
    } catch (RemoteException e) {
      Log.w("BysePlayerActivity", "The app is no longer waiting for the playlist", e);
    }
    replyTo = null;
  }
}
