// ApnaGallery — minimal web stub. Saving to the Gallery is a native-only
// feature; on the web this rejects and the app falls back to the browser
// download. The real implementation lives in android/src/main/java.
(function (global) {
  function ApnaGalleryWeb() {}
  ApnaGalleryWeb.prototype.saveToGallery = function () {
    return Promise.reject(new Error("ApnaGallery is not available on web"));
  };
  var plugin = null;
  try {
    if (global.Capacitor && global.Capacitor.registerPlugin) {
      plugin = global.Capacitor.registerPlugin("ApnaGallery", {
        web: function () { return Promise.resolve(new ApnaGalleryWeb()); }
      });
    }
  } catch (e) { plugin = null; }
  if (typeof module !== "undefined" && module.exports) {
    module.exports = { ApnaGallery: plugin };
  }
})(typeof window !== "undefined" ? window : globalThis);
