// Optional extra for long AI operations (FR-012): after a form marked with data-submit-lock is sent, its submit
// button is disabled and shows the text of its data-busy-text attribute ("Generuję…", "Oceniam…").
// Forms work without this script; the server rejects a second concurrent request anyway ("in progress").
(function () {
  'use strict';

  document.addEventListener('submit', function (event) {
    var form = event.target;
    if (!(form instanceof HTMLFormElement) || !form.hasAttribute('data-submit-lock') || event.defaultPrevented) {
      return;
    }
    form.querySelectorAll('button[type="submit"][data-busy-text]').forEach(function (button) {
      button.setAttribute('data-idle-text', button.textContent);
      button.textContent = button.getAttribute('data-busy-text');
      button.setAttribute('aria-busy', 'true');
      // disabled after the submit event, so the browser still sends the form
      setTimeout(function () { button.disabled = true; }, 0);
    });
  });

  // Coming back with the browser's Back button may restore the page from cache: unlock the buttons again.
  window.addEventListener('pageshow', function () {
    document.querySelectorAll('button[data-idle-text]').forEach(function (button) {
      button.textContent = button.getAttribute('data-idle-text');
      button.removeAttribute('data-idle-text');
      button.removeAttribute('aria-busy');
      button.disabled = false;
    });
  });
})();
