/*!
 * 觅光 · 前台交互脚本
 * 顶部导航 / 提示条 / 点赞 / 评论与楼中楼 / 照片灯箱 / 音乐播放器
 */
(function () {
    'use strict';

    /* ==================== 工具 ==================== */

    function $(sel, root) { return (root || document).querySelector(sel); }
    function $$(sel, root) { return Array.prototype.slice.call((root || document).querySelectorAll(sel)); }

    /** 轻提示 */
    function toast(msg, type) {
        var wrap = $('.toast-wrap');
        if (!wrap) {
            wrap = document.createElement('div');
            wrap.className = 'toast-wrap';
            document.body.appendChild(wrap);
        }
        var el = document.createElement('div');
        el.className = 'toast' + (type ? ' ' + type : '');
        el.textContent = msg;
        wrap.appendChild(el);
        setTimeout(function () {
            el.style.transition = 'opacity .3s, transform .3s';
            el.style.opacity = '0';
            el.style.transform = 'translateY(-10px)';
            setTimeout(function () { el.remove(); }, 320);
        }, 2600);
    }
    window.mgToast = toast;

    /** 统一 POST（JSON）；captcha 为算术验证码答案（走 X-Captcha 头） */
    function postJson(url, data, captcha) {
        return fetch(url, {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
                'X-Requested-With': 'XMLHttpRequest',
                'X-Captcha': captcha || ''
            },
            body: JSON.stringify(data || {})
        }).then(function (r) { return r.json(); });
    }

    /** 刷新验证码图（点击 / 提交失败后调用） */
    function refreshCaptcha(scope) {
        $$('img.captcha-img', scope).forEach(function (img) {
            img.src = '/api/captcha?t=' + Date.now();
        });
    }

    /** 统一 POST（表单串） */
    function postForm(url, data) {
        var body = Object.keys(data || {}).map(function (k) {
            return encodeURIComponent(k) + '=' + encodeURIComponent(data[k]);
        }).join('&');
        return fetch(url, {
            method: 'POST',
            headers: {
                'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8',
                'X-Requested-With': 'XMLHttpRequest'
            },
            body: body
        }).then(function (r) { return r.json(); });
    }

    /* ==================== 顶部导航 ==================== */

    function initHeader() {
        var header = $('.site-header');
        var toggle = $('.nav-toggle');
        var nav = $('.main-nav');

        if (header) {
            var onScroll = function () {
                header.classList.toggle('scrolled', window.scrollY > 8);
            };
            window.addEventListener('scroll', onScroll, { passive: true });
            onScroll();
        }

        if (toggle && nav) {
            toggle.addEventListener('click', function () {
                nav.classList.toggle('open');
            });
            // 点到导航以外就收起
            document.addEventListener('click', function (e) {
                if (!nav.contains(e.target) && !toggle.contains(e.target)) {
                    nav.classList.remove('open');
                }
            });
        }
    }

    /* ==================== 回到顶部 ==================== */

    function initBackTop() {
        var btn = $('.back-top');
        if (!btn) return;
        window.addEventListener('scroll', function () {
            btn.classList.toggle('show', window.scrollY > 420);
        }, { passive: true });
        btn.addEventListener('click', function () {
            window.scrollTo({ top: 0, behavior: 'smooth' });
        });
    }

    /* ==================== 点赞 ==================== */

    function initLike() {
        var btn = $('#like-btn');
        if (!btn) return;
        btn.addEventListener('click', function () {
            if (btn.classList.contains('liked')) {
                toast('已经点过赞啦 ~');
                return;
            }
            var id = btn.getAttribute('data-id');
            postForm('/api/like', { id: id }).then(function (res) {
                if (res.code === 200) {
                    btn.classList.add('liked');
                    var num = btn.querySelector('.num');
                    if (num) num.textContent = res.data;
                    toast('感谢你的赞 ✨', 'ok');
                } else {
                    toast(res.msg || '操作失败', 'err');
                }
            }).catch(function () { toast('网络异常，请稍后重试', 'err'); });
        });
    }

    /* ==================== 评论（含楼中楼） ==================== */

    function escapeHtml(s) {
        return String(s == null ? '' : s)
            .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
    }

    function nowText() {
        var d = new Date();
        function p(n) { return n < 10 ? '0' + n : '' + n; }
        return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate())
            + ' ' + p(d.getHours()) + ':' + p(d.getMinutes());
    }

    function initComments() {
        var form = $('#comment-form');
        if (!form) return;

        var blogId = form.getAttribute('data-blog-id');

        // 提交主评论
        form.addEventListener('submit', function (e) {
            e.preventDefault();
            var nickname = form.querySelector('[name=nickname]').value.trim();
            var email = form.querySelector('[name=email]').value.trim();
            var content = form.querySelector('[name=content]').value.trim();
            var capEl = form.querySelector('[name=captcha]');
            if (!content) { toast('说点什么再发表吧 ~', 'err'); return; }

            var btn = form.querySelector('button[type=submit]');
            btn.disabled = true;
            postJson('/api/comment', {
                blogId: Number(blogId), parentId: 0,
                nickname: nickname, email: email, content: content
            }, capEl ? capEl.value.trim() : '').then(function (res) {
                if (res.code === 200) {
                    form.querySelector('[name=content]').value = '';
                    toast(res.msg || '评论发表成功', 'ok');
                    setTimeout(function () { location.reload(); }, 900);
                } else {
                    toast(res.msg || '评论失败', 'err');
                    refreshCaptcha(form);
                    if (capEl) capEl.value = '';
                }
            }).catch(function () { toast('网络异常', 'err'); })
              .then(function () { btn.disabled = false; });
        });

        // 回复（楼中楼）
        $$('.reply-toggle').forEach(function (b) {
            b.addEventListener('click', function () {
                var id = b.getAttribute('data-id');
                var box = $('#reply-box-' + id);
                if (!box) return;
                var isOpen = box.classList.contains('open');
                $$('.reply-box.open').forEach(function (o) { o.classList.remove('open'); });
                if (!isOpen) {
                    box.classList.add('open');
                    var ta = box.querySelector('textarea');
                    if (ta) ta.focus();
                    // 打开时才加载验证码图，保证 session 里的答案和这张图对应
                    refreshCaptcha(box);
                }
            });
        });

        // 提交回复
        $$('.reply-form').forEach(function (rf) {
            rf.addEventListener('submit', function (e) {
                e.preventDefault();
                var parentId = rf.getAttribute('data-parent');
                var content = rf.querySelector('textarea').value.trim();
                var capEl = rf.querySelector('[name=captcha]');
                if (!content) { toast('回复内容不能为空', 'err'); return; }

                var nick = rf.getAttribute('data-nickname') || '游客';
                postJson('/api/comment', {
                    blogId: Number(blogId), parentId: Number(parentId),
                    nickname: nick, content: content
                }, capEl ? capEl.value.trim() : '').then(function (res) {
                    if (res.code === 200) {
                        toast(res.msg || '回复成功', 'ok');
                        setTimeout(function () { location.reload(); }, 900);
                    } else {
                        toast(res.msg || '回复失败', 'err');
                        refreshCaptcha(rf);
                        if (capEl) capEl.value = '';
                    }
                }).catch(function () { toast('网络异常', 'err'); });
            });
            // 取消
            var cancel = rf.parentNode.querySelector('.reply-cancel');
            if (cancel) {
                cancel.addEventListener('click', function () {
                    rf.parentNode.classList.remove('open');
                });
            }
        });
    }

    /* ==================== 留言板 ==================== */

    function initMessages() {
        var form = $('#message-form');
        if (!form) return;

        form.addEventListener('submit', function (e) {
            e.preventDefault();
            var nickname = form.querySelector('[name=nickname]').value.trim();
            var content = form.querySelector('[name=content]').value.trim();
            var capEl = form.querySelector('[name=captcha]');
            if (!content) { toast('写点内容再留言吧 ~', 'err'); return; }

            var btn = form.querySelector('button[type=submit]');
            btn.disabled = true;
            postJson('/api/message', {
                parentId: 0, nickname: nickname, content: content
            }, capEl ? capEl.value.trim() : '').then(function (res) {
                if (res.code === 200) {
                    form.querySelector('[name=content]').value = '';
                    toast('留言成功', 'ok');
                    setTimeout(function () { location.reload(); }, 700);
                } else {
                    toast(res.msg || '留言失败', 'err');
                    refreshCaptcha(form);
                    if (capEl) capEl.value = '';
                }
            }).catch(function () { toast('网络异常', 'err'); })
              .then(function () { btn.disabled = false; });
        });

        $$('.reply-toggle').forEach(function (b) {
            b.addEventListener('click', function () {
                var id = b.getAttribute('data-id');
                var box = $('#reply-box-' + id);
                if (!box) return;
                var isOpen = box.classList.contains('open');
                $$('.reply-box.open').forEach(function (o) { o.classList.remove('open'); });
                if (!isOpen) {
                    box.classList.add('open');
                    var ta = box.querySelector('textarea');
                    if (ta) ta.focus();
                    // 打开时才加载验证码图，保证 session 里的答案和这张图对应
                    refreshCaptcha(box);
                }
            });
        });

        $$('.reply-form').forEach(function (rf) {
            rf.addEventListener('submit', function (e) {
                e.preventDefault();
                var parentId = rf.getAttribute('data-parent');
                var content = rf.querySelector('textarea').value.trim();
                var capEl = rf.querySelector('[name=captcha]');
                if (!content) { toast('回复内容不能为空', 'err'); return; }
                var nick = rf.getAttribute('data-nickname') || '游客';
                postJson('/api/message', {
                    parentId: Number(parentId), nickname: nick, content: content
                }, capEl ? capEl.value.trim() : '').then(function (res) {
                    if (res.code === 200) {
                        toast(res.msg || '回复成功', 'ok');
                        setTimeout(function () { location.reload(); }, 900);
                    } else {
                        toast(res.msg || '回复失败', 'err');
                        refreshCaptcha(rf);
                        if (capEl) capEl.value = '';
                    }
                }).catch(function () { toast('网络异常', 'err'); });
            });
            var cancel = rf.parentNode.querySelector('.reply-cancel');
            if (cancel) {
                cancel.addEventListener('click', function () {
                    rf.parentNode.classList.remove('open');
                });
            }
        });
    }

    /* ==================== 照片灯箱 ==================== */

    function initLightbox() {
        var items = $$('.photo-item');
        var box = $('.lightbox');
        if (!items.length || !box) return;

        var img = box.querySelector('.lightbox img');
        var capTitle = box.querySelector('.lightbox-cap h4');
        var capDesc = box.querySelector('.lightbox-cap p');
        var capLoc = box.querySelector('.lightbox-cap .loc');
        var index = 0;

        function show(i) {
            index = (i + items.length) % items.length;
            var el = items[index];
            img.src = el.getAttribute('data-url');
            capTitle.textContent = el.getAttribute('data-title') || '';
            capDesc.textContent = el.getAttribute('data-desc') || '';
            var loc = el.getAttribute('data-place');
            var time = el.getAttribute('data-time');
            capLoc.textContent = [loc, time].filter(Boolean).join(' · ');
        }

        items.forEach(function (el, i) {
            el.addEventListener('click', function () {
                show(i);
                box.classList.add('open');
                document.body.style.overflow = 'hidden';
            });
        });

        box.querySelector('.lightbox-close').addEventListener('click', close);
        box.querySelector('.lightbox-nav.prev').addEventListener('click', function (e) { e.stopPropagation(); show(index - 1); });
        box.querySelector('.lightbox-nav.next').addEventListener('click', function (e) { e.stopPropagation(); show(index + 1); });
        box.addEventListener('click', function (e) { if (e.target === box) close(); });
        document.addEventListener('keydown', function (e) {
            if (!box.classList.contains('open')) return;
            if (e.key === 'Escape') close();
            if (e.key === 'ArrowLeft') show(index - 1);
            if (e.key === 'ArrowRight') show(index + 1);
        });

        function close() {
            box.classList.remove('open');
            document.body.style.overflow = '';
        }
    }

    /* ==================== 音乐播放器 ==================== */

    function initPlayer() {
        var audio = $('#mg-audio');
        if (!audio) return;

        var list = window.MG_PLAYLIST || [];
        if (!list.length) return;

        var cur = 0;
        var cover = $('#music-cover');
        var title = $('#music-title');
        var artist = $('#music-artist');
        var fill = $('#progress-fill');
        var curTime = $('#time-current');
        var durTime = $('#time-total');
        var bar = $('#progress-bar');
        var playBtn = $('#btn-play');
        var prevBtn = $('#btn-prev');
        var nextBtn = $('#btn-next');
        var modeBtn = $('#btn-mode');
        var miniPlay = $('#mini-play');
        var miniCover = $('#mini-cover');
        var miniTitle = $('#mini-title');
        var miniArtist = $('#mini-artist');

        var repeatAll = true;

        /* ---------- 跨页续播：播放状态存 localStorage ---------- */
        var STORE_KEY = 'mg-player';
        var lastSave = 0;
        var pendingSeek = 0;

        function readState() {
            try { return JSON.parse(localStorage.getItem(STORE_KEY) || 'null'); } catch (e) { return null; }
        }

        function saveState(playing) {
            try {
                localStorage.setItem(STORE_KEY, JSON.stringify({
                    i: cur,
                    t: audio.currentTime || 0,
                    p: playing === undefined ? !audio.paused : playing,
                    r: repeatAll
                }));
            } catch (e) { /* 隐私模式下 localStorage 可能不可用，忽略 */ }
        }

        /** 自动续播被浏览器拦截时，给一个"点这里继续"的浮动入口 */
        function showResumeBar() {
            if ($('#resumeBar')) return;
            var el = document.createElement('button');
            el.id = 'resumeBar';
            el.type = 'button';
            el.innerHTML = '♪ 继续播放「' + (list[cur] ? list[cur].title : '') + '」';
            el.addEventListener('click', function () {
                play();
            });
            document.body.appendChild(el);
            // 用户随手一点页面也能恢复播放，成功就把提示收起来
            document.addEventListener('click', function once() {
                document.removeEventListener('click', once);
                audio.play().then(function () { setIcon(true); hideResumeBar(); }).catch(function () { /* 留给按钮 */ });
            });
        }

        function hideResumeBar() {
            var el = $('#resumeBar');
            if (el) el.remove();
        }

        /* ---------- 歌词：LRC 解析 + 滚动高亮 ---------- */
        var lyricsBox = $('#lyrics');
        var lyricsInner = $('#lyricsInner');
        var lrcLines = [];      // DOM 行
        var lrcTimes = [];      // 每行对应的时间（秒）
        var lrcTimed = false;
        var lrcActive = -1;

        function parseLrc(text) {
            var lines = [];
            var timed = false;
            if (!text) return {lines: lines, timed: false};
            text.split(/\r?\n/).forEach(function (raw) {
                var line = raw.trim();
                if (!line) return;
                var head = line.match(/^((?:\[\d{1,2}:\d{1,2}(?:[.:]\d{1,3})?\])+)(.*)$/);
                if (head) {
                    timed = true;
                    var content = head[2].trim();
                    var stamps = head[1].match(/\[\d{1,2}:\d{1,2}(?:[.:]\d{1,3})?\]/g) || [];
                    stamps.forEach(function (st) {
                        var p = st.match(/\[(\d{1,2}):(\d{1,2})(?:[.:](\d{1,3}))?\]/);
                        var sec = parseInt(p[1], 10) * 60 + parseInt(p[2], 10);
                        if (p[3]) {
                            var frac = p[3].length === 1 ? p[3] * 100 : (p[3].length === 2 ? p[3] * 10 : p[3]);
                            sec += parseInt(frac, 10) / 1000;
                        }
                        lines.push({t: sec, text: content});
                    });
                } else {
                    lines.push({t: -1, text: line});
                }
            });
            if (timed) lines.sort(function (a, b) { return a.t - b.t; });
            return {lines: lines, timed: timed};
        }

        function renderLyrics(song) {
            if (!lyricsInner) return;
            lrcLines = [];
            lrcTimes = [];
            lrcActive = -1;
            lyricsInner.innerHTML = '';

            var parsed = parseLrc(song ? song.lyrics : '');
            lrcTimed = parsed.timed;

            if (!parsed.lines.length) {
                var empty = document.createElement('div');
                empty.className = 'lyrics-line lyrics-empty';
                empty.textContent = '🎵 纯音乐，请欣赏';
                lyricsInner.appendChild(empty);
                return;
            }
            parsed.lines.forEach(function (l, idx) {
                var d = document.createElement('div');
                d.className = 'lyrics-line';
                d.textContent = l.text || '· · ·';
                if (l.t >= 0) {
                    d.classList.add('clickable');
                    d.title = '点击跳到这里';
                    d.addEventListener('click', function () {
                        audio.currentTime = l.t;
                        if (audio.paused) play();
                    });
                }
                lyricsInner.appendChild(d);
                lrcLines.push(d);
                lrcTimes.push(l.t);
            });
        }

        function syncLyrics() {
            if (!lyricsBox || lrcTimed === false || !lrcLines.length) return;
            var t = audio.currentTime + 0.25;
            var idx = 0;
            for (var i = 0; i < lrcTimes.length; i++) {
                if (lrcTimes[i] <= t) idx = i; else break;
            }
            if (idx === lrcActive) return;
            lrcActive = idx;
            lrcLines.forEach(function (el, i) { el.classList.toggle('active', i === idx); });
            var line = lrcLines[idx];
            if (line) {
                // 只滚歌词容器，不带着整页跳
                var top = line.offsetTop - lyricsBox.clientHeight / 2 + line.offsetHeight / 2;
                lyricsBox.scrollTo({top: top, behavior: 'smooth'});
            }
        }

        function fmt(s) {
            if (!isFinite(s)) return '00:00';
            var m = Math.floor(s / 60), sec = Math.floor(s % 60);
            return (m < 10 ? '0' + m : m) + ':' + (sec < 10 ? '0' + sec : sec);
        }

        function load(i) {
            cur = (i + list.length) % list.length;
            var song = list[cur];
            audio.src = song.url;
            if (title) title.textContent = song.title;
            if (artist) artist.textContent = song.artist || '未知歌手';
            if (cover) cover.src = song.cover || '/img/cover/01.jpg';
            if (miniCover) miniCover.src = song.cover || '/img/cover/01.jpg';
            if (miniTitle) miniTitle.textContent = song.title;
            if (miniArtist) miniArtist.textContent = song.artist || '未知歌手';

            renderLyrics(song);

            $$('.playlist-item').forEach(function (el, idx) {
                el.classList.toggle('playing', idx === cur);
            });
        }

        function play(silent) {
            audio.play().then(function () {
                setIcon(true);
                hideResumeBar();
            }).catch(function () {
                // 切页续播被拦截是常态，不打提示，交给"继续播放"浮动入口
                if (!silent) toast('浏览器拦截了自动播放，点一下播放键即可', 'err');
                setIcon(false);
            });
        }

        function pause() {
            audio.pause();
            setIcon(false);
        }

        function setIcon(playing) {
            if (playBtn) playBtn.textContent = playing ? '❚❚' : '▶';
            if (miniPlay) miniPlay.textContent = playing ? '❚❚' : '▶';
            if (cover) cover.classList.toggle('spinning', playing);
            if (miniCover) miniCover.classList.toggle('spin', playing);
        }

        if (playBtn) playBtn.addEventListener('click', function () { audio.paused ? play() : pause(); });
        if (miniPlay) miniPlay.addEventListener('click', function () { audio.paused ? play() : pause(); });
        if (prevBtn) prevBtn.addEventListener('click', function () { load(cur - 1); play(); });
        if (nextBtn) nextBtn.addEventListener('click', function () { load(cur + 1); play(); });
        if (modeBtn) {
            modeBtn.addEventListener('click', function () {
                repeatAll = !repeatAll;
                modeBtn.textContent = repeatAll ? '↻' : '↺';
                modeBtn.title = repeatAll ? '列表循环' : '单曲循环';
                toast(repeatAll ? '列表循环' : '单曲循环');
                saveState();
            });
        }

        audio.addEventListener('timeupdate', function () {
            if (audio.duration) {
                var pct = (audio.currentTime / audio.duration) * 100;
                if (fill) fill.style.width = pct + '%';
                if (curTime) curTime.textContent = fmt(audio.currentTime);
            }
            syncLyrics();
            // 每秒落一次进度，供切页后接着播
            var now = Date.now();
            if (now - lastSave > 1000) {
                lastSave = now;
                saveState();
            }
        });
        audio.addEventListener('loadedmetadata', function () {
            if (durTime) durTime.textContent = fmt(audio.duration);
            if (pendingSeek > 0 && pendingSeek < audio.duration - 1) {
                audio.currentTime = pendingSeek;
            }
            pendingSeek = 0;
        });
        audio.addEventListener('play', function () { setIcon(true); saveState(true); });
        audio.addEventListener('pause', function () { setIcon(false); saveState(false); });
        audio.addEventListener('ended', function () {
            if (repeatAll) {
                load(cur + 1);
                play();
            } else {
                audio.currentTime = 0;
                play();
            }
        });

        if (bar) {
            bar.addEventListener('click', function (e) {
                var rect = bar.getBoundingClientRect();
                var pct = (e.clientX - rect.left) / rect.width;
                if (audio.duration) {
                    audio.currentTime = pct * audio.duration;
                }
            });
        }

        $$('.playlist-item').forEach(function (el, idx) {
            el.addEventListener('click', function () {
                if (idx === cur && !audio.paused) {
                    pause();
                } else {
                    load(idx);
                    play();
                }
            });
        });

        // 点击封面也切播放
        if (cover) {
            cover.addEventListener('click', function () { audio.paused ? play() : pause(); });
        }

        // 离开页面前把最新进度存下来
        window.addEventListener('pagehide', function () { saveState(); });
        document.addEventListener('visibilitychange', function () {
            if (document.visibilityState === 'hidden') saveState();
        });

        /* ---------- 启动：优先接着上次的位置播 ---------- */
        var saved = readState();
        if (saved && typeof saved.r === 'boolean') {
            repeatAll = saved.r;
            if (modeBtn) {
                modeBtn.textContent = repeatAll ? '↻' : '↺';
                modeBtn.title = repeatAll ? '列表循环' : '单曲循环';
            }
        }
        pendingSeek = (saved && saved.t > 0.5) ? saved.t : 0;
        load(saved && typeof saved.i === 'number' ? saved.i : 0);
        setIcon(false);

        if (saved && saved.p) {
            // 上次在播：试着自动接上（浏览器可能拦截，拦了就出个继续播放的提示）
            play(true);
            setTimeout(function () {
                if (audio.paused) showResumeBar();
            }, 600);
        }
    }

    /* ==================== 图片懒加载兜底 ==================== */

    function initLazy() {
        $$('img[loading=lazy]').forEach(function (img) {
            img.addEventListener('error', function () {
                if (!img.dataset.fallback) {
                    img.dataset.fallback = '1';
                    img.src = '/img/cover/01.jpg';
                }
            });
        });
    }

    /* ==================== 复制代码块 ==================== */

    function initCopyCode() {
        $$('.article-content pre').forEach(function (pre) {
            var code = pre.querySelector('code');
            var lang = '代码';
            if (code) {
                var m = (code.className || '').match(/language-([\w-]+)/);
                if (m) {
                    lang = m[1].toUpperCase();
                }
                // highlight.js 语法高亮（lib 本地化，断网可用）
                if (window.hljs) {
                    try { window.hljs.highlightBlock(code); } catch (e) { /* 高亮失败不影响展示 */ }
                }
            }

            // 头部工具条：语言标签 + 复制按钮
            var bar = document.createElement('div');
            bar.className = 'code-bar';

            var label = document.createElement('span');
            label.className = 'code-lang';
            label.textContent = lang;

            var btn = document.createElement('button');
            btn.textContent = '复制';
            btn.className = 'copy-code';
            btn.addEventListener('click', function () {
                var text = code ? code.innerText : pre.innerText;
                if (navigator.clipboard) {
                    navigator.clipboard.writeText(text).then(function () {
                        btn.textContent = '已复制';
                        toast('代码已复制到剪贴板', 'ok');
                        setTimeout(function () { btn.textContent = '复制'; }, 1800);
                    });
                } else {
                    toast('当前浏览器不支持一键复制', 'err');
                }
            });

            bar.appendChild(label);
            bar.appendChild(btn);
            pre.style.position = 'relative';
            pre.insertBefore(bar, pre.firstChild);
        });
    }

    /* ==================== 深色模式（Butterfly 式：记忆偏好 + 跟随系统） ==================== */

    function initTheme() {
        var btn = $('#themeToggle');
        if (!btn) return;
        var icon = function () {
            btn.textContent = document.documentElement.classList.contains('dark') ? '☀️' : '🌙';
        };
        icon();
        btn.addEventListener('click', function () {
            var dark = document.documentElement.classList.toggle('dark');
            localStorage.setItem('mg-theme', dark ? 'dark' : 'light');
            icon();
            toast(dark ? '已切换到深色模式' : '已切换到浅色模式');
        });
    }

    /* ==================== 文章目录 TOC（滚动高亮当前小节） ==================== */

    function initToc() {
        var widget = $('#tocWidget');
        var box = $('#toc');
        var content = $('.article-content');
        if (!widget || !box || !content) return;

        var heads = $$('h2, h3', content);
        if (heads.length < 2) return;   // 太短的文章不值得放目录

        var links = [];
        heads.forEach(function (h, i) {
            if (!h.id) h.id = 'h-' + i;
            var a = document.createElement('a');
            a.href = '#' + h.id;
            a.textContent = h.textContent;
            a.className = h.tagName === 'H3' ? 'toc-h3' : 'toc-h2';
            a.addEventListener('click', function (e) {
                e.preventDefault();
                var top = h.getBoundingClientRect().top + window.pageYOffset - 80;
                window.scrollTo({ top: top, behavior: 'smooth' });
            });
            box.appendChild(a);
            links.push(a);
        });
        widget.style.display = '';

        function mark() {
            var cur = 0;
            var y = window.pageYOffset + 100;
            heads.forEach(function (h, i) {
                if (h.getBoundingClientRect().top + window.pageYOffset <= y) cur = i;
            });
            links.forEach(function (a, i) { a.classList.toggle('active', i === cur); });
        }
        window.addEventListener('scroll', mark, { passive: true });
        mark();
    }

    /* ==================== 阅读进度条（文章页顶部细条） ==================== */

    function initReadProgress() {
        var bar = $('#readProgress');
        if (!bar) return;
        function update() {
            var doc = document.documentElement;
            var total = doc.scrollHeight - window.innerHeight;
            var pct = total > 0 ? (window.pageYOffset / total) * 100 : 0;
            bar.style.width = Math.min(100, Math.max(0, pct)) + '%';
        }
        window.addEventListener('scroll', update, { passive: true });
        window.addEventListener('resize', update);
        update();
    }

    /* ==================== 文章图片点击放大 ==================== */

    function initImgViewer() {
        var content = $('.article-content');
        if (!content) return;

        var mask = document.createElement('div');
        mask.className = 'img-viewer';
        mask.innerHTML = '<img src="" alt="">';
        var big = mask.querySelector('img');
        document.body.appendChild(mask);

        function close() { mask.classList.remove('show'); }
        mask.addEventListener('click', close);
        document.addEventListener('keydown', function (e) {
            if (e.key === 'Escape') close();
        });

        $$('img', content).forEach(function (img) {
            img.loading = 'lazy';   // 正文图片统一懒加载（列表页在模板里已带 loading=lazy）
            img.style.cursor = 'zoom-in';
            img.addEventListener('click', function () {
                big.src = img.src;
                mask.classList.add('show');
            });
        });
    }

    /* ==================== 数学公式前台渲染（KaTeX，本地库按需加载） ==================== */

    function initMath() {
        var content = $('.article-content');
        if (!content) return;

        // 只在正文里真的出现公式时才加载 KaTeX（约 70KB），没有就不拖累普通文章
        var hasDollar = /\$\$[\s\S]+?\$\$|\$[^\$\n]+?\$/.test(content.textContent || '');
        var hasNode = content.querySelector('.vditor-math, .language-math, [data-type="math-inline"], [data-type="math-block"]');
        if (!hasDollar && !hasNode) return;

        var css = document.createElement('link');
        css.rel = 'stylesheet';
        css.href = '/lib/vditor/js/katex/katex.min.css';
        document.head.appendChild(css);
        var js = document.createElement('script');
        js.src = '/lib/vditor/js/katex/katex.min.js';
        js.onload = renderAll;
        document.head.appendChild(js);

        function renderEl(el, display) {
            var tex = el.getAttribute('data-math') || el.textContent || '';
            try {
                window.katex.render(tex, el, { displayMode: display, throwOnError: false });
            } catch (e) { /* 公式有误保持原样展示 */ }
        }

        function renderAll() {
            if (!window.katex) return;
            // ① Vditor 编辑器保存时输出的公式容器
            $$('.vditor-math, .language-math', content).forEach(function (el) {
                renderEl(el, el.tagName === 'DIV' || el.classList.contains('language-math'));
            });
            // ② 老文章 / 手写 Markdown 里的 $...$、$$...$$ 纯文本
            walkText(content);
        }

        function walkText(root) {
            var walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, null);
            var nodes = [];
            while (walker.nextNode()) {
                var v = walker.currentNode.nodeValue || '';
                if (v.indexOf('$') > -1) nodes.push(walker.currentNode);
            }
            var re = /\$\$([\s\S]+?)\$\$|\$([^$\n]+?)\$/g;
            nodes.forEach(function (node) {
                var text = node.nodeValue;
                if (node.parentNode && /^(CODE|PRE|A|SCRIPT|STYLE)$/.test(node.parentNode.nodeName)) return;
                re.lastIndex = 0;
                if (!re.test(text)) return;
                re.lastIndex = 0;
                var frag = document.createDocumentFragment();
                var last = 0, m;
                while ((m = re.exec(text)) !== null) {
                    if (m.index > last) frag.appendChild(document.createTextNode(text.slice(last, m.index)));
                    var span = document.createElement('span');
                    span.className = 'mg-math';
                    frag.appendChild(span);
                    try {
                        window.katex.render(m[1] || m[2], span, { displayMode: !!m[1], throwOnError: false });
                    } catch (e) {
                        span.textContent = m[0];
                    }
                    last = m.index + m[0].length;
                }
                if (last < text.length) frag.appendChild(document.createTextNode(text.slice(last)));
                node.parentNode.replaceChild(frag, node);
            });
        }
    }

    /* ==================== 正文外链防护（nofollow + 跳转确认） ==================== */

    function initExtLink() {
        var content = $('.article-content');
        if (!content) return;

        $$('a[href]', content).forEach(function (a) {
            var href = a.getAttribute('href') || '';
            if (!/^https?:\/\//i.test(href)) return;
            // 本站链接放行
            var host = a.hostname || '';
            if (host && host === location.hostname) return;

            a.target = '_blank';
            a.rel = 'nofollow noopener noreferrer';
            a.classList.add('ext-link');
            a.addEventListener('click', function (e) {
                if (sessionStorage.getItem('mg-ext-ok') === '1') return;
                e.preventDefault();
                confirmGo(href);
            });
        });

        function confirmGo(href) {
            var mask = document.createElement('div');
            mask.className = 'ext-confirm';
            mask.innerHTML =
                '<div class="ext-panel">' +
                '  <div class="ext-title">🧭 即将离开本站</div>' +
                '  <p class="ext-tip">你点击的链接指向外部网站，请注意甄别内容安全：</p>' +
                '  <p class="ext-url"></p>' +
                '  <label class="ext-remember"><input type="checkbox"> 本次浏览不再提示</label>' +
                '  <div class="ext-btns">' +
                '    <button type="button" class="btn btn-ghost" data-act="cancel">取消</button>' +
                '    <button type="button" class="btn btn-primary" data-act="go">继续访问</button>' +
                '  </div>' +
                '</div>';
            mask.querySelector('.ext-url').textContent = href;
            document.body.appendChild(mask);
            setTimeout(function () { mask.classList.add('show'); }, 10);

            function close() {
                mask.classList.remove('show');
                setTimeout(function () { mask.remove(); }, 200);
            }
            mask.addEventListener('click', function (e) {
                var act = e.target.getAttribute && e.target.getAttribute('data-act');
                if (e.target === mask || act === 'cancel') { close(); return; }
                if (act === 'go') {
                    if (mask.querySelector('.ext-remember input').checked) {
                        sessionStorage.setItem('mg-ext-ok', '1');
                    }
                    window.open(href, '_blank', 'noopener');
                    close();
                }
            });
            document.addEventListener('keydown', function esc(e) {
                if (e.key === 'Escape') { close(); document.removeEventListener('keydown', esc); }
            });
        }
    }

    /* ==================== 写作热力图（GitHub contributions 风格） ==================== */

    function initHeatmap() {
        var box = $('#heatmap');
        if (!box) return;
        fetch('/api/writing-heatmap')
            .then(function (r) { return r.json(); })
            .then(function (res) {
                if (res.code !== 200 || !res.data) return;
                render(res.data);
            })
            .catch(function () { /* 数据拿不到就空着，不影响页面 */ });

        function render(data) {
            var today = new Date();
            // 从今年 1 月 1 日往回对齐到周日，构成完整周列
            var start = new Date(today.getFullYear(), 0, 1);
            start.setDate(start.getDate() - start.getDay());

            var d = new Date(start);
            var grid = document.createElement('div');
            grid.className = 'heatmap-grid';
            var col = null;
            var monthMarks = [];
            var lastMonth = -1;

            while (d <= today) {
                if (d.getDay() === 0) {   // 新的一周 = 新的一列
                    col = document.createElement('div');
                    col.className = 'heatmap-col';
                    grid.appendChild(col);
                    if (d.getMonth() !== lastMonth) {
                        lastMonth = d.getMonth();
                        monthMarks.push({ col: grid.children.length - 1, label: (lastMonth + 1) + '月' });
                    }
                }
                var key = d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate());
                var n = data[key] || 0;
                var level = n === 0 ? 0 : n === 1 ? 1 : n <= 2 ? 2 : n <= 4 ? 3 : 4;
                var cell = document.createElement('span');
                cell.className = 'heatmap-cell lv' + level;
                cell.setAttribute('data-tip', key + ' · ' + n + ' 篇');
                if (col) col.appendChild(cell);
                d.setDate(d.getDate() + 1);
            }
            box.appendChild(grid);

            // 图例
            var legend = document.createElement('div');
            legend.className = 'heatmap-legend';
            legend.innerHTML = '<span>少</span><span class="heatmap-cell lv0"></span><span class="heatmap-cell lv1"></span>' +
                '<span class="heatmap-cell lv2"></span><span class="heatmap-cell lv3"></span><span class="heatmap-cell lv4"></span><span>多</span>';
            box.appendChild(legend);

            function pad(x) { return x < 10 ? '0' + x : '' + x; }
        }
    }

    /* ==================== 复制本文链接 ==================== */

    function initCopyLink() {
        var btn = $('#copyLink');
        if (!btn) return;
        btn.addEventListener('click', function () {
            var url = location.href;
            if (navigator.clipboard) {
                navigator.clipboard.writeText(url).then(function () {
                    btn.textContent = '✅ 已复制，去分享吧';
                    toast('链接已复制到剪贴板', 'ok');
                    setTimeout(function () { btn.textContent = '🔗 复制本文链接'; }, 2200);
                });
            } else {
                toast('当前浏览器不支持一键复制', 'err');
            }
        });
    }

    /* ==================== 友链在线申请 ==================== */

    function initFriendApply() {
        var form = $('#friend-apply-form');
        if (!form) return;

        form.addEventListener('submit', function (e) {
            e.preventDefault();
            var name = form.querySelector('[name=name]').value.trim();
            var url = form.querySelector('[name=url]').value.trim();
            var desc = form.querySelector('[name=description]').value.trim();
            var logo = form.querySelector('[name=logo]').value.trim();
            if (!name || !url || !desc) { toast('站点名称、地址、描述都要填哦', 'err'); return; }
            if (!/^https?:\/\//.test(url)) { toast('站点地址要以 http(s):// 开头', 'err'); return; }

            var btn = form.querySelector('button[type=submit]');
            btn.disabled = true;
            postJson('/api/friend/apply', { name: name, url: url, description: desc, logo: logo })
                .then(function (res) {
                    if (res.code === 200) {
                        form.reset();
                        toast(res.msg || '申请已提交', 'ok');
                    } else {
                        toast(res.msg || '申请失败', 'err');
                    }
                }).catch(function () { toast('网络异常', 'err'); })
                  .then(function () { btn.disabled = false; });
        });
    }

    /* ==================== 页脚运行天数 ==================== */

    function initSiteDays() {
        var el = $('#siteDays');
        if (!el) return;
        var launch = new Date(el.getAttribute('data-launch') || '2026-09-17');
        var days = Math.max(1, Math.floor((Date.now() - launch.getTime()) / 86400000));
        el.textContent = days;
    }

    /* ==================== 键盘快捷键：/ 或 Ctrl+K 直达搜索 ==================== */

    function initHotkeySearch() {
        document.addEventListener('keydown', function (e) {
            if ((e.ctrlKey || e.metaKey) && (e.key === 'k' || e.key === 'K')) {
                e.preventDefault();
                focusSearch();
                return;
            }
            if (e.key === '/' && !e.ctrlKey && !e.metaKey && !e.altKey) {
                var t = e.target;
                var typing = t && (t.tagName === 'INPUT' || t.tagName === 'TEXTAREA'
                    || t.tagName === 'SELECT' || t.isContentEditable);
                if (!typing) {
                    e.preventDefault();
                    focusSearch();
                }
            }
        });

        function focusSearch() {
            var input = $('.nav-search input');
            if (!input) return;
            input.focus();
            input.select();
            input.style.boxShadow = '0 0 0 2px var(--gold, #cf9330)';
            setTimeout(function () { input.style.boxShadow = ''; }, 900);
        }
    }

    /* ==================== 搜索输入建议（对标 Butterfly 本地搜索） ==================== */

    function initSuggest() {
        var input = $('.nav-search input');
        if (!input || input.getAttribute('data-suggest')) return;
        input.setAttribute('data-suggest', '1');
        var box = document.createElement('div');
        box.className = 'suggest-box';
        input.parentElement.style.position = 'relative';
        input.parentElement.appendChild(box);
        var timer = null;

        input.addEventListener('input', function () {
            clearTimeout(timer);
            var kw = input.value.trim();
            if (!kw) { hide(); return; }
            timer = setTimeout(function () {
                fetch('/api/search/suggest?q=' + encodeURIComponent(kw))
                    .then(function (r) { return r.json(); })
                    .then(function (res) {
                        render(res.data || [], kw);
                    })
                    .catch(function () { hide(); });
            }, 220);
        });
        input.addEventListener('blur', function () { setTimeout(hide, 180); });

        function render(items, kw) {
            box.innerHTML = '';
            if (!items.length) { hide(); return; }
            items.forEach(function (it) {
                var a = document.createElement('a');
                a.className = 'suggest-item';
                a.href = it.slug ? '/post/' + it.slug : '/blog/' + it.id;
                // 标题命中部分加粗高亮（textContent 拆分，天然防 XSS）
                var title = String(it.title || '');
                var low = title.toLowerCase(), k = kw.toLowerCase(), idx = low.indexOf(k);
                if (idx >= 0) {
                    a.appendChild(document.createTextNode(title.slice(0, idx)));
                    var mk = document.createElement('mark');
                    mk.textContent = title.slice(idx, idx + kw.length);
                    a.appendChild(mk);
                    a.appendChild(document.createTextNode(title.slice(idx + kw.length)));
                } else {
                    a.textContent = title;
                }
                box.appendChild(a);
            });
            box.classList.add('open');
        }
        function hide() { box.classList.remove('open'); }
    }

    /* ==================== 搜索页关键词高亮 ==================== */

    function initSearchHighlight() {
        if (location.pathname !== '/search') return;
        var kw = new URLSearchParams(location.search).get('keyword');
        if (!kw || kw.trim().length < 1) return;
        kw = kw.trim();
        $$('.post-title a, .post-summary').forEach(function (el) {
            highlight(el, kw);
        });

        // 只处理文本节点，避免碰坏标签结构
        function highlight(el, kw) {
            var walker = document.createTreeWalker(el, NodeFilter.SHOW_TEXT, null);
            var nodes = [];
            while (walker.nextNode()) nodes.push(walker.currentNode);
            nodes.forEach(function (node) {
                var text = node.nodeValue;
                var idx = text.toLowerCase().indexOf(kw.toLowerCase());
                if (idx < 0) return;
                var frag = document.createDocumentFragment();
                var pos = 0;
                while (idx >= 0) {
                    frag.appendChild(document.createTextNode(text.slice(pos, idx)));
                    var mk = document.createElement('mark');
                    mk.className = 'kw-mark';
                    mk.textContent = text.slice(idx, idx + kw.length);
                    frag.appendChild(mk);
                    pos = idx + kw.length;
                    idx = text.toLowerCase().indexOf(kw.toLowerCase(), pos);
                }
                frag.appendChild(document.createTextNode(text.slice(pos)));
                node.parentNode.replaceChild(frag, node);
            });
        }
    }

    /* ==================== 复制正文追加版权（Butterfly 复制保护） ==================== */

    function initCopyCopyright() {
        var content = $('.article-content');
        if (!content || content.getAttribute('data-copy-right')) return;
        content.setAttribute('data-copy-right', '1');
        content.addEventListener('copy', function (e) {
            var sel = String(window.getSelection() || '');
            if (sel.length < 30) return;   // 小段摘抄不打扰
            var title = document.title;
            var url = location.origin + location.pathname;
            var extra = '\n\n———————————————\n'
                + '转载请注明：' + title + '\n'
                + '本文出自觅光博客，原文链接：' + url;
            if (e.clipboardData) {
                e.clipboardData.setData('text/plain', sel + extra);
                e.preventDefault();
            }
        });
    }

    /* ==================== 代码块折叠 / 展开 ==================== */

    function initCodeFold() {
        $$('.article-content pre').forEach(function (pre) {
            if (pre.getAttribute('data-foldable')) return;
            // 延迟到高亮完成后再量高度
            setTimeout(function () {
                if (pre.offsetHeight < 420) return;
                pre.setAttribute('data-foldable', '1');
                pre.classList.add('folded');
                var bar = pre.querySelector('.code-bar');
                if (!bar) return;
                var btn = document.createElement('button');
                btn.className = 'fold-code';
                btn.textContent = '展开';
                btn.addEventListener('click', function () {
                    var folded = pre.classList.toggle('folded');
                    btn.textContent = folded ? '展开' : '折叠';
                });
                bar.insertBefore(btn, bar.firstChild);
            }, 60);
        });
    }

    /* ==================== 阅读模式（专注正文） ==================== */

    function initReadingMode() {
        var btn = $('#readModeBtn');
        if (!btn) return;
        var body = document.body;
        function on() {
            body.classList.add('reading-mode');
            btn.textContent = '⤴ 退出阅读';
            btn.classList.add('active');
            toast('阅读模式：按 Esc 或再点一次退出', 'ok');
        }
        function off() {
            body.classList.remove('reading-mode');
            btn.textContent = '📖 阅读模式';
            btn.classList.remove('active');
        }
        btn.addEventListener('click', function () {
            body.classList.contains('reading-mode') ? off() : on();
        });
        document.addEventListener('keydown', function (e) {
            if (e.key === 'Escape' && body.classList.contains('reading-mode')) off();
        });
    }

    /* ==================== 页面预加载（instant.page 思路：悬停 65ms 预取） ==================== */

    function initPrefetch() {
        var hoverTimer = null, lastUrl = '';
        document.addEventListener('mouseover', function (e) {
            var a = e.target.closest && e.target.closest('a[href]');
            if (!a || !a.origin || a.origin !== location.origin) return;
            if (a.pathname === location.pathname) return;
            if (/^(\/admin|\/api|\/h2-console|\/upload)/.test(a.pathname)) return;
            var url = a.pathname + a.search;
            if (url === lastUrl) return;
            clearTimeout(hoverTimer);
            hoverTimer = setTimeout(function () {
                if (document.querySelector('link[rel="prefetch"][href$="' + cssEscape(url) + '"]')) return;
                var link = document.createElement('link');
                link.rel = 'prefetch';
                link.href = url;
                document.head.appendChild(link);
                lastUrl = url;
            }, 65);
        });
        document.addEventListener('mouseout', function () { clearTimeout(hoverTimer); });

        function cssEscape(s) { return (window.CSS && CSS.escape) ? CSS.escape(s) : s.replace(/["\\]/g, '\\$&'); }
    }

    /* ==================== 评论 / 留言 emoji 表情选择器 ==================== */

    var EMOJIS = ['😀', '😂', '🤣', '😊', '😍', '😘', '😎', '🤔', '😴', '😭',
        '😡', '🥳', '🤗', '🤝', '👍', '👎', '👏', '🙏', '💪', '🎉',
        '❤️', '💔', '✨', '🔥', '🌟', '💯', '☕', '🍵', '🍰', '🍺',
        '🐶', '🐱', '🦋', '🌸', '🌈', '☀️', '🌙', '⚡', '📚', '💻'];

    function initEmojiPicker() {
        ['comment-form', 'message-form'].forEach(function (id) {
            var form = document.getElementById(id);
            if (!form) return;
            var ta = form.querySelector('textarea[name=content]');
            if (!ta || form.querySelector('.emoji-btn')) return;

            var btn = document.createElement('button');
            btn.type = 'button';
            btn.className = 'emoji-btn';
            btn.textContent = '😊 表情';

            var panel = document.createElement('div');
            panel.className = 'emoji-panel';
            EMOJIS.forEach(function (emo) {
                var s = document.createElement('span');
                s.textContent = emo;
                s.addEventListener('click', function () {
                    insertAtCursor(ta, emo);
                    panel.classList.remove('open');
                    ta.focus();
                });
                panel.appendChild(s);
            });

            btn.addEventListener('click', function (e) {
                e.preventDefault();
                panel.classList.toggle('open');
            });
            document.addEventListener('click', function (e) {
                if (!panel.contains(e.target) && e.target !== btn) panel.classList.remove('open');
            });

            var foot = form.querySelector('.form-foot');
            (foot && foot.parentElement || form).insertBefore(btn, foot);
            form.insertBefore(panel, foot);
        });
    }

    function insertAtCursor(ta, text) {
        var start = ta.selectionStart, end = ta.selectionEnd;
        ta.value = ta.value.slice(0, start) + text + ta.value.slice(end);
        ta.selectionStart = ta.selectionEnd = start + text.length;
    }

    /* ==================== 分享弹层（复制链接 + 二维码，纯本地不引外网） ==================== */

    function initShare() {
        var modal = $('#shareModal');
        if (!modal || modal.getAttribute('data-ready')) return;
        modal.setAttribute('data-ready', '1');
        var btn = $('#shareBtn');
        var qrBox = $('#shareQr');

        function open() {
            if (qrBox && window.QRCode) {
                qrBox.innerHTML = '';
                try {
                    new QRCode(qrBox, {
                        text: location.origin + location.pathname,
                        width: 160, height: 160,
                        colorDark: '#3a3a3a', colorLight: '#ffffff'
                    });
                } catch (e) { /* 二维码失败不影响复制链接 */ }
            }
            modal.classList.add('open');
        }
        function close() { modal.classList.remove('open'); }

        if (btn) btn.addEventListener('click', open);
        modal.addEventListener('click', function (e) {
            if (e.target === modal || e.target.classList.contains('share-close')) close();
        });
        document.addEventListener('keydown', function (e) {
            if (e.key === 'Escape') close();
        });

        var copyBtn = $('#shareCopy');
        if (copyBtn) {
            copyBtn.addEventListener('click', function () {
                var url = location.origin + location.pathname;
                if (navigator.clipboard) {
                    navigator.clipboard.writeText(url).then(function () {
                        toast('链接已复制，快去分享吧', 'ok');
                    });
                } else {
                    toast('当前浏览器不支持一键复制', 'err');
                }
            });
        }
        // 移动端优先走系统原生分享
        var nativeBtn = $('#shareNative');
        if (nativeBtn && navigator.share) {
            nativeBtn.style.display = '';
            nativeBtn.addEventListener('click', function () {
                navigator.share({ title: document.title, url: location.href }).catch(function () { });
            });
        }
    }

    /* ==================== 站点公告条 ==================== */

    function initNotice() {
        var bar = $('#siteNoticeBar');
        if (!bar) return;
        var key = 'mg-notice-dismissed';
        var tag = bar.getAttribute('data-tag') || '';
        try {
            if (sessionStorage.getItem(key) === tag) { bar.remove(); return; }
        } catch (e) { /* 隐私模式忽略 */ }
        var closeBtn = bar.querySelector('.notice-close');
        if (closeBtn) {
            closeBtn.addEventListener('click', function () {
                bar.style.transition = 'opacity .3s, transform .3s';
                bar.style.opacity = '0';
                bar.style.transform = 'translateY(-100%)';
                setTimeout(function () { bar.remove(); }, 320);
                try { sessionStorage.setItem(key, tag); } catch (e) { }
            });
        }
    }

    /* ==================== 打赏卡片（对齐 Butterfly 主题的打赏弹层） ==================== */

    function initReward() {
        var btn = $('#rewardBtn');
        var modal = $('#rewardModal');
        if (!btn || !modal) return;

        function close() { modal.classList.remove('open'); }
        btn.addEventListener('click', function () { modal.classList.add('open'); });
        modal.addEventListener('click', function (e) {
            if (e.target === modal || e.target.classList.contains('reward-close')) close();
        });
        document.addEventListener('keydown', function (e) {
            if (e.key === 'Escape') close();
        });

        // 两个码都在时给 tab 切换；只有一个就直接显示那一个
        var tabs = modal.querySelectorAll('.reward-tab');
        var panes = modal.querySelectorAll('.reward-pane');
        if (tabs.length > 1) {
            tabs.forEach(function (t) {
                t.addEventListener('click', function () {
                    tabs.forEach(function (x) { x.classList.remove('active'); });
                    panes.forEach(function (x) { x.classList.remove('active'); });
                    t.classList.add('active');
                    var pane = modal.querySelector('#' + t.getAttribute('data-pane'));
                    if (pane) pane.classList.add('active');
                });
            });
        }
    }

    /* ==================== 初始化 ==================== */

    document.addEventListener('DOMContentLoaded', function () {
        initHeader();
        initBackTop();
        initLike();
        initComments();
        initMessages();
        initLightbox();
        initPlayer();
        initLazy();
        initCopyCode();
        initTheme();
        initToc();
        initReadProgress();
        initImgViewer();
        initCopyLink();
        initSiteDays();
        initHotkeySearch();
        initSuggest();
        initSearchHighlight();
        initCopyCopyright();
        initCodeFold();
        initReadingMode();
        initMath();
        initExtLink();
        initHeatmap();
        initPrefetch();
        initEmojiPicker();
        initShare();
        initNotice();
        initFriendApply();
        initReward();
    });

})();
