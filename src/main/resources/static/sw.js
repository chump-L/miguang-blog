/*!
 * 觅光博客 Service Worker（PWA 离线增强）
 * 策略：HTML 页面 network-first（内容更新即时可见，断网时回落缓存）；
 *       静态资源 / 上传图片 stale-while-revalidate（先给缓存，后台静默更新）。
 * 后台管理（/admin、/api、/h2-console）完全不拦截，一律直连。
 */
(function () {
    'use strict';

    var CACHE = 'miguang-v2';
    var CORE = ['/css/main.css', '/js/main.js', '/manifest.webmanifest', '/img/icons/icon.svg'];
    var BYPASS = ['/admin', '/api/', '/h2-console', '/logout'];

    self.addEventListener('install', function (e) {
        e.waitUntil(
            caches.open(CACHE)
                .then(function (c) { return c.addAll(CORE); })
                .then(function () { return self.skipWaiting(); })
        );
    });

    self.addEventListener('activate', function (e) {
        e.waitUntil(
            caches.keys()
                .then(function (keys) {
                    return Promise.all(keys.filter(function (k) { return k !== CACHE; })
                        .map(function (k) { return caches.delete(k); }));
                })
                .then(function () { return self.clients.claim(); })
        );
    });

    self.addEventListener('fetch', function (e) {
        var req = e.request;
        if (req.method !== 'GET') { return; }
        var url = new URL(req.url);
        if (url.origin !== location.origin) { return; }
        var path = url.pathname;
        for (var i = 0; i < BYPASS.length; i++) {
            if (path.indexOf(BYPASS[i]) === 0) { return; }   // 管理端/接口直连，绝不缓存
        }

        // HTML：network-first，断网回落缓存
        var accept = req.headers.get('accept') || '';
        if (accept.indexOf('text/html') !== -1) {
            e.respondWith(
                fetch(req).then(function (res) {
                    var copy = res.clone();
                    caches.open(CACHE).then(function (c) { c.put(req, copy); });
                    return res;
                }).catch(function () {
                    return caches.match(req);
                })
            );
            return;
        }

        // 静态资源：stale-while-revalidate
        e.respondWith(
            caches.match(req).then(function (hit) {
                var net = fetch(req).then(function (res) {
                    if (res && res.ok) {
                        var copy = res.clone();
                        caches.open(CACHE).then(function (c) { c.put(req, copy); });
                    }
                    return res;
                }).catch(function () { return hit; });
                return hit || net;
            })
        );
    });
})();
