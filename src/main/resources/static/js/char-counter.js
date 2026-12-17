// Optional extra for the practice answer (mockup 04): keeps "212 / 4000" up to date while typing. The server
// renders the count at page load and enforces the limit (FR-026); the field works without this script.
(function () {
  'use strict';

  document.addEventListener('DOMContentLoaded', function () {
    document.querySelectorAll('[data-counter-for]').forEach(function (counter) {
      var field = document.getElementById(counter.getAttribute('data-counter-for'));
      var template = counter.getAttribute('data-counter-text');
      if (!field || !template) {
        return;
      }
      var update = function () { counter.textContent = template.replace('{0}', field.value.length); };
      field.addEventListener('input', update);
      update();
    });
  });
})();
