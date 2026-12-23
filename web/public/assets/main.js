/* School Bus · comportamiento del sitio
   Todo es progresivo: la página funciona sin JavaScript.
   No usa cookies, almacenamiento local ni rastreadores. */
(function () {
  'use strict';

  /* --- Menú móvil --- */
  var toggle = document.querySelector('.nav-toggle');
  var mobileNav = document.getElementById('menu-movil');

  if (toggle && mobileNav) {
    var toggleLabel = toggle.querySelector('.sr-only');

    function setMenu(open) {
      if (open) {
        mobileNav.removeAttribute('hidden');
      } else {
        mobileNav.setAttribute('hidden', '');
      }
      toggle.setAttribute('aria-expanded', open ? 'true' : 'false');
      if (toggleLabel) toggleLabel.textContent = open ? 'Cerrar menú' : 'Abrir menú';
    }

    toggle.addEventListener('click', function () {
      setMenu(mobileNav.hasAttribute('hidden'));
    });

    mobileNav.addEventListener('click', function (event) {
      if (event.target.tagName === 'A') setMenu(false);
    });
  }

  /* --- Utilidades --- */
  function humanSize(bytes) {
    if (!bytes || isNaN(bytes)) return '';
    var mb = bytes / (1024 * 1024);
    return mb.toFixed(1).replace('.', ',') + ' MB';
  }

  function formatDate(iso) {
    if (!iso) return '';
    var date = new Date(iso);
    if (isNaN(date.getTime())) return iso;
    return date.toLocaleDateString('es-ES', { day: 'numeric', month: 'long', year: 'numeric' });
  }

  function setText(selector, value) {
    var node = document.querySelector(selector);
    if (node && value) node.textContent = value;
  }

  /* --- Metadatos de la versión publicada --- */
  fetch('{{BASE}}/release.json', { headers: { accept: 'application/json' } })
    .then(function (response) {
      if (!response.ok) throw new Error('release ' + response.status);
      return response.json();
    })
    .then(function (release) {
      setText('[data-release-version]', release.version);
      setText('[data-release-size]', humanSize(release.sizeBytes));
      setText('[data-release-date]', formatDate(release.publishedAt));
      setText('[data-release-sha]', release.sha256);

      document.querySelectorAll('[data-download]').forEach(function (link) {
        link.setAttribute('href', release.downloadUrl || '{{DOWNLOAD_URL}}');
        link.setAttribute('download', release.file || '');
      });

      var status = document.querySelector('[data-release-status]');
      if (status) {
        status.textContent = 'Versión ' + release.version + ', ' + humanSize(release.sizeBytes) +
          '. Huella SHA-256 publicada.';
      }
    })
    .catch(function () {
      var status = document.querySelector('[data-release-status]');
      if (status) {
        status.textContent = 'No se pudo consultar la versión en este momento. La descarga directa sigue disponible.';
      }
    });

  /* --- Copiar huellas --- */
  document.querySelectorAll('[data-copy-target]').forEach(function (button) {
    button.addEventListener('click', function () {
      var target = document.querySelector(button.getAttribute('data-copy-target'));
      if (!target) return;

      var text = target.textContent.trim();
      var done = function () {
        var original = button.textContent;
        button.textContent = 'Copiado';
        setTimeout(function () { button.textContent = original; }, 1800);
      };

      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(done, function () {});
      } else {
        var range = document.createRange();
        range.selectNodeContents(target);
        var selection = window.getSelection();
        selection.removeAllRanges();
        selection.addRange(range);
      }
    });
  });
})();
