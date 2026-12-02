package com.koodo.webly.browser

import android.webkit.JavascriptInterface

/**
 * Object exposed to pages as `WeblyBridge`. Powers the Notification API polyfill
 * (WebView has no web notifications) and blob: downloads.
 */
class SiteBridge(private val activity: BrowserActivity) {
    @JavascriptInterface
    fun notificationPermission(): String = activity.notificationPermissionState()

    @JavascriptInterface
    fun requestNotificationPermission(callbackId: String) {
        activity.runOnUiThread { activity.requestNotificationPermissionFromPage(callbackId) }
    }

    @JavascriptInterface
    fun showNotification(title: String, body: String, tag: String) {
        activity.runOnUiThread { activity.showWebNotification(title, body, tag) }
    }

    @JavascriptInterface
    fun saveDataUrl(dataUrl: String, fileName: String) {
        activity.runOnUiThread { activity.saveDataUrl(dataUrl, fileName) }
    }

    companion object {
        const val NAME = "WeblyBridge"

        val NOTIFICATION_POLYFILL = """
(function(){
  if (window.__weblyNotif || typeof WeblyBridge === 'undefined') return;
  window.__weblyNotif = true;
  window.__weblyCb = {};
  function N(title, opts) {
    opts = opts || {};
    this.title = String(title); this.body = opts.body || ''; this.tag = opts.tag || '';
    this.onclick = null; this.onclose = null; this.onshow = null; this.onerror = null;
    if (N.permission === 'granted') WeblyBridge.showNotification(this.title, String(this.body), String(this.tag));
  }
  N.prototype.close = function(){};
  N.prototype.addEventListener = function(){};
  N.prototype.removeEventListener = function(){};
  Object.defineProperty(N, 'permission', { get: function(){ return WeblyBridge.notificationPermission(); } });
  N.requestPermission = function(cb) {
    return new Promise(function(resolve) {
      var id = 'r' + Date.now() + Math.random();
      window.__weblyCb[id] = function(r) { try { if (cb) cb(r); } catch (e) {} resolve(r); };
      WeblyBridge.requestNotificationPermission(id);
    });
  };
  window.Notification = N;
})();
""".trimIndent()

        fun blobDownloadScript(blobUrl: String, fileName: String): String = """
(function(){
  var x = new XMLHttpRequest();
  x.open('GET', ${org.json.JSONObject.quote(blobUrl)}, true);
  x.responseType = 'blob';
  x.onload = function() {
    var r = new FileReader();
    r.onloadend = function() { WeblyBridge.saveDataUrl(r.result, ${org.json.JSONObject.quote(fileName)}); };
    r.readAsDataURL(x.response);
  };
  x.send();
})();
""".trimIndent()
    }
}
