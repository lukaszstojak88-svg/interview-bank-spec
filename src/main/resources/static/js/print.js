// Optional extra for the set page (FR-023): shows buttons marked with data-print and opens the print dialog.
// Without JavaScript the buttons stay hidden; the browser's own print uses the same @media print styles.
(function () {
  'use strict';

  document.addEventListener('DOMContentLoaded', function () {
    document.querySelectorAll('button[data-print]').forEach(function (button) {
      button.hidden = false;
      button.addEventListener('click', function () { window.print(); });
    });
  });
})();
