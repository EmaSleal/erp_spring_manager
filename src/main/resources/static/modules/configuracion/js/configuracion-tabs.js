/**
 * T-060: sincronización de la URL (?tab=<slug>) al cambiar de tab en /configuracion
 * y activación en sitio desde enlaces internos ([data-activar-tab]).
 * Expone window.ConfiguracionTabs para pruebas unitarias con node --test.
 */
(function (global) {
    'use strict';

    const SLUG_VALIDO = /^[a-z0-9-]+$/;

    function esSlugValido(slug) {
        return typeof slug === 'string' && SLUG_VALIDO.test(slug);
    }

    /**
     * Construye la URL relativa (pathname + search + hash) con ?tab=<slug>,
     * preservando otros parámetros de consulta y el hash.
     */
    function construirUrlConTab(hrefActual, slug) {
        if (!esSlugValido(slug)) return null;
        const base = 'http://localhost';
        let url;
        try {
            url = new URL(hrefActual || '/configuracion', base);
        } catch (e) {
            url = new URL('/configuracion', base);
        }
        url.searchParams.set('tab', slug);
        return url.pathname + url.search + url.hash;
    }

    /**
     * Actualiza la barra de direcciones mediante history.replaceState sin recargar.
     */
    function sincronizarUrlTab(slug, win) {
        const w = win || global;
        if (!esSlugValido(slug) || !w || !w.history || typeof w.history.replaceState !== 'function' || !w.location) {
            return null;
        }
        const hrefActual = w.location.href
            || ((w.location.pathname || '/configuracion') + (w.location.search || '') + (w.location.hash || ''));
        const nuevaUrl = construirUrlConTab(hrefActual, slug);
        if (!nuevaUrl) return null;
        w.history.replaceState(null, '', nuevaUrl);
        return nuevaUrl;
    }

    /**
     * Busca el botón del tab por su slug y lo muestra con Bootstrap Tab API.
     * Devuelve true si el tab existe y fue activado; false si no está disponible.
     */
    function activarTabPorSlug(slug, doc, bs) {
        const d = doc || global.document;
        const B = bs || global.bootstrap;
        if (!esSlugValido(slug) || !d || typeof d.querySelector !== 'function') return false;
        const btn = d.querySelector('#configTabs [data-tab-slug="' + slug + '"]');
        if (!btn) return false;
        if (B && B.Tab) {
            const instancia = typeof B.Tab.getOrCreateInstance === 'function'
                ? B.Tab.getOrCreateInstance(btn)
                : new B.Tab(btn);
            instancia.show();
            return true;
        }
        return false;
    }

    function buscarEnlaceActivarTab(target) {
        if (!target) return null;
        if (typeof target.closest === 'function') {
            return target.closest('[data-activar-tab]');
        }
        let nodo = target;
        while (nodo) {
            if (typeof nodo.getAttribute === 'function' && nodo.getAttribute('data-activar-tab')) {
                return nodo;
            }
            nodo = nodo.parentElement || nodo.parentNode || null;
        }
        return null;
    }

    function enlazarTabs(doc, win, bs) {
        const d = doc || global.document;
        const w = win || global;
        if (!d || typeof d.addEventListener !== 'function') return;
        if (d.__configuracionTabsEnlazado) return;
        d.__configuracionTabsEnlazado = true;

        d.addEventListener('shown.bs.tab', function (event) {
            const target = event && event.target;
            if (!target || typeof target.getAttribute !== 'function') return;
            const slug = target.getAttribute('data-tab-slug');
            if (esSlugValido(slug)) {
                sincronizarUrlTab(slug, w);
            }
        });

        d.addEventListener('click', function (event) {
            const enlace = buscarEnlaceActivarTab(event && event.target);
            if (!enlace) return;
            const slug = enlace.getAttribute('data-activar-tab');
            if (activarTabPorSlug(slug, d, bs)) {
                if (typeof event.preventDefault === 'function') {
                    event.preventDefault();
                }
            }
        });
    }

    global.ConfiguracionTabs = {
        construirUrlConTab,
        sincronizarUrlTab,
        activarTabPorSlug,
        enlazarTabs
    };

    const doc = global.document;
    if (doc && typeof doc.addEventListener === 'function') {
        doc.addEventListener('DOMContentLoaded', function () {
            enlazarTabs(doc, global, global.bootstrap);
        });
    }
})(typeof window !== 'undefined' ? window : globalThis);
