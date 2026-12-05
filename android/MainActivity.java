package co.cuentasclaras.app;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.webkit.*;
import android.widget.Toast;
import java.io.*;
import java.util.Arrays;
import org.json.JSONArray;
import org.json.JSONException;

public final class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final String HOME = "https://" + HOST + "/index.html";
    private static final int OPEN = 1, SAVE = 2, CAMERA = 3;
    private WebView web;
    private ValueCallback<Uri[]> chooser;
    private PermissionRequest camera;
    private OutputStream output;

    private static boolean local(Uri uri) {
        return "https".equals(uri.getScheme()) && HOST.equals(uri.getEncodedAuthority());
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.setBackgroundColor(0xff000000);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (!local(uri)) return null;
                String path = uri.getPath();
                if (path != null && path.matches("/[a-zA-Z0-9_./-]+") && !path.contains("..")) {
                    String file = path.substring(1);
                    try {
                        String ext = MimeTypeMap.getFileExtensionFromUrl(file);
                        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
                        if ("js".equals(ext)) mime = "application/javascript";
                        if ("svg".equals(ext)) mime = "image/svg+xml";
                        if ("webmanifest".equals(ext)) mime = "application/manifest+json";
                        return new WebResourceResponse(mime, null, getAssets().open(file));
                    } catch (IOException missing) { /* Return a local 404. */ }
                }
                return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, null);
            }

            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (local(uri) && "/index.html".equals(uri.getPath())) return false;
                if (request.isForMainFrame() && request.hasGesture() && "https".equals(uri.getScheme())) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); }
                    catch (ActivityNotFoundException ignored) { notice("No hay un navegador disponible."); }
                }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> result, FileChooserParams params) {
                if (chooser != null) chooser.onReceiveValue(null);
                chooser = result;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
                String[] types = params.getAcceptTypes();
                String type = types.length == 1 && types[0].matches("[a-zA-Z0-9.+-]+/[a-zA-Z0-9.+*-]+") ? types[0] : "*/*";
                intent.setType(type);
                try { startActivityForResult(intent, OPEN); }
                catch (ActivityNotFoundException error) { chooser.onReceiveValue(null); chooser = null; }
                return true;
            }

            @Override public void onPermissionRequest(PermissionRequest request) {
                if (!local(request.getOrigin()) || camera != null ||
                    !Arrays.asList(request.getResources()).contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) {
                    request.deny();
                    return;
                }
                camera = request;
                if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) finishCamera(true);
                else requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA);
            }
            @Override public void onPermissionRequestCanceled(PermissionRequest request) {
                if (camera == request) camera = null;
            }

            @Override public boolean onJsPrompt(WebView view, String url, String message, String value, JsPromptResult result) {
                if (!local(Uri.parse(url)) || !message.startsWith("cc-export/")) return false;
                try {
                    if ("cc-export/open".equals(message)) {
                        JSONArray args = new JSONArray(value);
                        String mime = args.getString(0);
                        if (!"image/png".equals(mime) && !"application/json".equals(mime)) throw new IOException();
                        String name = args.getString(1).replaceAll("[^a-zA-Z0-9._-]", "_");
                        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType(mime).putExtra(Intent.EXTRA_TITLE, name);
                        startActivityForResult(intent, SAVE);
                    } else if ("cc-export/write".equals(message) && output != null && value.length() <= 65536) {
                        output.write(Base64.decode(value, Base64.DEFAULT));
                    } else if ("cc-export/close".equals(message) && output != null) {
                        output.close();
                        output = null;
                    } else throw new IOException();
                    result.confirm("ok");
                } catch (IOException | JSONException | RuntimeException error) {
                    closeOutput();
                    result.cancel();
                    notice("No se pudo guardar el archivo.");
                }
                return true;
            }
        });
        setContentView(web);
        web.loadUrl(HOME);
    }

    private void finishCamera(boolean granted) {
        if (camera == null) return;
        if (granted) camera.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
        else camera.deny();
        camera = null;
    }
    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(code, permissions, grants);
        if (code == CAMERA) finishCamera(grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED);
    }
    @Override protected void onActivityResult(int code, int status, Intent data) {
        super.onActivityResult(code, status, data);
        Uri file = status == RESULT_OK && data != null ? data.getData() : null;
        if (file != null && !"content".equals(file.getScheme())) file = null;
        if (code == OPEN && chooser != null) {
            chooser.onReceiveValue(file == null ? null : new Uri[]{file});
            chooser = null;
        } else if (code == SAVE) {
            closeOutput();
            try { if (file != null) output = getContentResolver().openOutputStream(file, "wt"); }
            catch (IOException | RuntimeException error) { notice("No se pudo abrir el archivo."); }
            web.evaluateJavascript("window.finishAndroidExport?.(" + (output != null) + ")", null);
        }
    }
    private void closeOutput() {
        if (output != null) try { output.close(); } catch (IOException ignored) {}
        output = null;
    }
    private void notice(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }

    @Override public void onBackPressed() {
        web.evaluateJavascript("(()=>{if(!document.querySelector('.dlg:not([hidden])'))return false;"
            + "document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true,cancelable:true}));return true})()", new ValueCallback<String>() {
            @Override public void onReceiveValue(String handled) {
                if ("true".equals(handled)) return;
                if (web.canGoBack()) web.goBack(); else finish();
            }
        });
    }
    @Override protected void onDestroy() {
        closeOutput();
        finishCamera(false);
        if (chooser != null) chooser.onReceiveValue(null);
        web.destroy();
        super.onDestroy();
    }
}
