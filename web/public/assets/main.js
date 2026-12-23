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
    var desktop = window.matchMedia('(min-width: 1001px)');

    var setMenu = function (open) {
      if (open) {
        mobileNav.removeAttribute('hidden');
      } else {
        mobileNav.setAttribute('hidden', '');
      }
      toggle.setAttribute('aria-expanded', open ? 'true' : 'false');
      if (toggleLabel) toggleLabel.textContent = open ? 'Cerrar menú' : 'Abrir menú';
    };

    toggle.addEventListener('click', function () {
      setMenu(mobileNav.hasAttribute('hidden'));
    });

    mobileNav.addEventListener('click', function (event) {
      var link = event.target.closest ? event.target.closest('a') : null;
      if (link) setMenu(false);
    });

    document.addEventListener('keydown', function (event) {
      if (event.key === 'Escape' && !mobileNav.hasAttribute('hidden')) {
        setMenu(false);
        toggle.focus();
      }
    });

    if (desktop.addEventListener) {
      desktop.addEventListener('change', function (event) {
        if (event.matches) setMenu(false);
      });
    }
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
  var copyStatus = document.querySelector('[data-copy-status]');

  function announceCopy(message) {
    if (!copyStatus) return;
    copyStatus.textContent = '';
    window.setTimeout(function () { copyStatus.textContent = message; }, 60);
  }

  function selectNode(node) {
    var range = document.createRange();
    range.selectNodeContents(node);
    var selection = window.getSelection();
    selection.removeAllRanges();
    selection.addRange(range);
  }

  document.querySelectorAll('[data-copy-target]').forEach(function (button) {
    var original = button.textContent;

    button.addEventListener('click', function () {
      var target = document.querySelector(button.getAttribute('data-copy-target'));
      if (!target) return;

      var text = target.textContent.trim();
      var done = function (message) {
        button.textContent = 'Copiado';
        announceCopy(message);
        window.setTimeout(function () { button.textContent = original; }, 2000);
      };
      var fallback = function () {
        selectNode(target);
        announceCopy('No se pudo copiar automáticamente. El texto está seleccionado; pulsa Ctrl+C para copiarlo.');
      };

      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(function () {
          done('Huella SHA-256 copiada al portapapeles.');
        }, fallback);
      } else {
        fallback();
      }
    });
  });
})();
