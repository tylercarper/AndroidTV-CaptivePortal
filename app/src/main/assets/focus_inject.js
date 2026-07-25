// focus_inject.js — injected into the portal page after load (SPEC §6, mode a: native focus).
//
// HARD RULE (SPEC §6): this script may only manage FOCUS and STYLING. It must NOT synthesize key
// events to activate controls — synthetic key events from injected JS are untrusted and won't work.
// Real activation comes from the native layer (WebView spatial nav, or the virtual cursor's touch
// events). Here we only (1) paint a high-contrast outline on whatever is focused, and (2) keep the
// focused element on-screen.
(function () {
  if (window.__hotelwifiFocusInjected) return;
  window.__hotelwifiFocusInjected = true;

  var STYLE_ID = 'hotelwifi-focus-style';
  if (!document.getElementById(STYLE_ID)) {
    var style = document.createElement('style');
    style.id = STYLE_ID;
    // A thick, high-contrast ring readable at TV viewing distance, on top of any page styles.
    style.textContent =
      '*:focus, *:focus-visible {' +
      '  outline: 4px solid #FFD400 !important;' +
      '  outline-offset: 2px !important;' +
      '  box-shadow: 0 0 0 4px rgba(0,0,0,0.6) !important;' +
      '  scroll-margin: 120px !important;' +
      '}';
    (document.head || document.documentElement).appendChild(style);
  }

  // Keep the focused element clear of the screen edges / overscan.
  document.addEventListener(
    'focusin',
    function (e) {
      var el = e.target;
      if (el && typeof el.scrollIntoView === 'function') {
        el.scrollIntoView({ block: 'center', inline: 'center' });
      }
    },
    true
  );

  // If nothing is focused yet, focus the first plausible interactive element so the D-pad has an
  // anchor to move from.
  if (!document.activeElement || document.activeElement === document.body) {
    var first = document.querySelector(
      'input, select, textarea, button, a[href], [tabindex]:not([tabindex="-1"])'
    );
    if (first && typeof first.focus === 'function') first.focus();
  }
})();
