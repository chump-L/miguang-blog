/*!
 * 觅光 · 后台交互脚本
 */
(function () {
    'use strict';

    /* 后台路径前缀与 CSRF token：由 layout/login 模板注入（window.ADMIN_BASE），
     * 没注入时退回默认值，保证脚本单独可用 */
    var ADMIN_BASE = window.ADMIN_BASE || '/admin';
    var CSRF_TOKEN = (document.querySelector('meta[name="csrf-token"]') || {}).content || '';

    function $(s, r) { return (r || document).querySelector(s); }
    function $$(s, r) { return Array.prototype.slice.call((r || document).querySelectorAll(s)); }

    /* ==================== 提示 ==================== */
    function toast(msg, type) {
        var wrap = $('.a-toast-wrap');
        if (!wrap) {
            wrap = document.createElement('div');
            wrap.className = 'a-toast-wrap';
            document.body.appendChild(wrap);
        }
        var el = document.createElement('div');
        el.className = 'a-toast' + (type ? ' ' + type : '');
        el.textContent = msg;
        wrap.appendChild(el);
        setTimeout(function () {
            el.style.transition = 'opacity .3s, transform .3s';
            el.style.opacity = '0';
            el.style.transform = 'translateX(20px)';
            setTimeout(function () { el.remove(); }, 320);
        }, 2400);
    }
    window.aToast = toast;

    /* ==================== 请求 ==================== */
    function postForm(url, data) {
        var body = Object.keys(data || {}).map(function (k) {
            return encodeURIComponent(k) + '=' + encodeURIComponent(data[k]);
        }).join('&');
        return fetch(url, {
            method: 'POST',
            headers: {
                'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8',
                'X-Requested-With': 'XMLHttpRequest',
                'X-CSRF-Token': CSRF_TOKEN
            },
            body: body
        }).then(function (r) { return r.json(); });
    }
    window.aPost = postForm;

    function getJson(url) {
        return fetch(url, {
            headers: { 'X-Requested-With': 'XMLHttpRequest', 'X-CSRF-Token': CSRF_TOKEN }
        }).then(function (r) { return r.json(); });
    }
    window.aGet = getJson;

    /* ==================== 侧栏（移动端抽屉） ==================== */
    function initSide() {
        var btn = $('.admin-menu-btn');
        var side = $('.admin-side');
        if (!btn || !side) return;
        btn.addEventListener('click', function () { side.classList.toggle('open'); });
        document.addEventListener('click', function (e) {
            if (side.classList.contains('open') && !side.contains(e.target) && !btn.contains(e.target)) {
                side.classList.remove('open');
            }
        });
    }

    /* ==================== 弹窗 ==================== */
    function openModal(id) {
        var m = $('#' + id);
        if (m) { m.classList.add('open'); document.body.style.overflow = 'hidden'; }
    }
    function closeModal(id) {
        var m = $('#' + id);
        if (m) { m.classList.remove('open'); document.body.style.overflow = ''; }
    }
    window.aOpenModal = openModal;
    window.aCloseModal = closeModal;

    function initModal() {
        $$('[data-modal]').forEach(function (b) {
            b.addEventListener('click', function () { openModal(b.getAttribute('data-modal')); });
        });
        $$('[data-modal-close]').forEach(function (b) {
            b.addEventListener('click', function () { closeModal(b.getAttribute('data-modal-close')); });
        });
        $$('.modal').forEach(function (m) {
            m.addEventListener('click', function (e) {
                if (e.target === m) { m.classList.remove('open'); document.body.style.overflow = ''; }
            });
        });
        document.addEventListener('keydown', function (e) {
            if (e.key === 'Escape') {
                $$('.modal.open').forEach(function (m) { m.classList.remove('open'); });
                document.body.style.overflow = '';
            }
        });
    }

    /* ==================== 删除确认 ==================== */
    function initDelete() {
        $$('[data-del]').forEach(function (btn) {
            btn.addEventListener('click', function () {
                var url = ADMIN_BASE + btn.getAttribute('data-del');
                var id = btn.getAttribute('data-id');
                var name = btn.getAttribute('data-name') || '这条记录';
                var tip = btn.getAttribute('data-tip') || '删除后不可恢复，确定继续吗？';
                if (!confirm('确定要删除「' + name + '」吗？\n' + tip)) return;

                btn.disabled = true;
                postForm(url, { id: id }).then(function (res) {
                    if (res.code === 200) {
                        toast(res.msg || '删除成功', 'ok');
                        var row = btn.closest('tr') || btn.closest('.photo-item') || btn.closest('.link-card');
                        if (row) {
                            row.style.transition = 'opacity .3s, transform .3s';
                            row.style.opacity = '0';
                            row.style.transform = 'translateX(-12px)';
                            setTimeout(function () { row.remove(); }, 320);
                        }
                        setTimeout(function () { location.reload(); }, 900);
                    } else {
                        toast(res.msg || '删除失败', 'err');
                        btn.disabled = false;
                    }
                }).catch(function () {
                    toast('网络异常', 'err');
                    btn.disabled = false;
                });
            });
        });
    }

    /* ==================== 编辑回填 ==================== */
    // 用法：<button data-edit="/admin/category/get" data-id="1" data-form="catForm">
    function initEdit() {
        $$('[data-edit]').forEach(function (btn) {
            btn.addEventListener('click', function () {
                var url = ADMIN_BASE + btn.getAttribute('data-edit');
                var id = btn.getAttribute('data-id');
                var formId = btn.getAttribute('data-form');
                var modalId = btn.getAttribute('data-target');
                getJson(url + '?id=' + id).then(function (res) {
                    if (res.code !== 200) { toast(res.msg || '读取失败', 'err'); return; }
                    var form = document.getElementById(formId);
                    if (form) {
                        var d = res.data || {};
                        Object.keys(d).forEach(function (k) {
                            var f = form.querySelector('[name=' + k + ']');
                            if (f) f.value = d[k] === null || d[k] === undefined ? '' : d[k];
                        });
                        var t = form.querySelector('[name=title]');
                        if (t) t.focus();
                    }
                    if (modalId) openModal(modalId);
                });
            });
        });
    }

    /* ==================== 图片上传 ==================== */
    // 用法：<div class="upload-box" data-upload data-target="#coverInput" data-preview="#coverPreview">
    function initUpload() {
        $$('[data-upload]').forEach(function (box) {
            var input = document.createElement('input');
            input.type = 'file';
            input.accept = 'image/*';
            input.style.display = 'none';
            box.appendChild(input);

            var target = document.querySelector(box.getAttribute('data-target'));
            var preview = document.querySelector(box.getAttribute('data-preview'));

            function doUpload(file) {
                var fd = new FormData();
                fd.append('file', file);
                box.querySelector('p').textContent = '上传中…';
                fetch(ADMIN_BASE + '/upload', {
                    method: 'POST',
                    headers: { 'X-Requested-With': 'XMLHttpRequest', 'X-CSRF-Token': CSRF_TOKEN },
                    body: fd
                }).then(function (r) { return r.json(); }).then(function (res) {
                    if (res.code === 200) {
                        if (target) target.value = res.data.url;
                        if (preview) {
                            preview.src = res.data.url;
                            preview.style.display = 'block';
                        }
                        var pv = box.parentNode.querySelector('.upload-preview .path');
                        if (pv) pv.textContent = res.data.url;
                        toast('图片上传成功', 'ok');
                    } else {
                        toast(res.msg || '上传失败', 'err');
                    }
                    box.querySelector('p').textContent = '点击选择图片，或把图片拖进来';
                }).catch(function () {
                    toast('上传失败，请检查网络', 'err');
                    box.querySelector('p').textContent = '点击选择图片，或把图片拖进来';
                });
            }

            box.addEventListener('click', function () { input.click(); });
            input.addEventListener('change', function () {
                if (input.files && input.files[0]) doUpload(input.files[0]);
            });
            ['dragenter', 'dragover'].forEach(function (ev) {
                box.addEventListener(ev, function (e) {
                    e.preventDefault();
                    box.style.borderColor = '#e6b054';
                    box.style.background = '#fffdf8';
                });
            });
            ['dragleave', 'drop'].forEach(function (ev) {
                box.addEventListener(ev, function (e) {
                    e.preventDefault();
                    box.style.borderColor = '';
                    box.style.background = '';
                });
            });
            box.addEventListener('drop', function (e) {
                if (e.dataTransfer.files && e.dataTransfer.files[0]) doUpload(e.dataTransfer.files[0]);
            });
        });
    }

    /* ==================== 表单提交（通用） ==================== */
    // 用法：<form data-ajax="/admin/category/save" data-after="reload">
    function initAjaxForm() {
        $$('form[data-ajax]').forEach(function (form) {
            form.addEventListener('submit', function (e) {
                e.preventDefault();
                var url = ADMIN_BASE + form.getAttribute('data-ajax');
                var after = form.getAttribute('data-after') || 'reload';
                var data = {};
                new FormData(form).forEach(function (v, k) { data[k] = v; });

                var btn = form.querySelector('button[type=submit]');
                if (btn) btn.disabled = true;

                postForm(url, data).then(function (res) {
                    if (res.code === 200) {
                        toast(res.msg || '操作成功', 'ok');
                        var modal = form.closest('.modal');
                        if (modal) modal.classList.remove('open');
                        if (after === 'reload') {
                            setTimeout(function () { location.reload(); }, 700);
                        } else if (after === 'reset') {
                            form.reset();
                        }
                    } else {
                        toast(res.msg || '操作失败', 'err');
                    }
                }).catch(function () { toast('网络异常', 'err'); })
                  .then(function () { if (btn) btn.disabled = false; });
            });
        });
    }

    /* ==================== 后台回复（评论 / 留言） ==================== */
    function initReply() {
        $$('[data-reply-url]').forEach(function (btn) {
            btn.addEventListener('click', function () {
                var url = ADMIN_BASE + btn.getAttribute('data-reply-url');
                var id = btn.getAttribute('data-id');
                var extra = btn.getAttribute('data-blog') || '';
                var content = prompt('以博主身份回复：');
                if (content === null) return;
                content = content.trim();
                if (!content) { toast('回复内容不能为空', 'err'); return; }

                var payload = { parentId: id, content: content };
                if (extra) payload.blogId = extra;

                postForm(url, payload).then(function (res) {
                    if (res.code === 200) {
                        toast('回复成功', 'ok');
                        setTimeout(function () { location.reload(); }, 700);
                    } else {
                        toast(res.msg || '回复失败', 'err');
                    }
                }).catch(function () { toast('网络异常', 'err'); });
            });
        });
    }

    /* ==================== 推荐开关 ==================== */
    function initToggleRecommend() {
        $$('[data-recommend]').forEach(function (btn) {
            btn.addEventListener('click', function () {
                var id = btn.getAttribute('data-id');
                var next = btn.getAttribute('data-recommend') === '1' ? 0 : 1;
                postForm(ADMIN_BASE + '/blog/recommend', { id: id, recommend: next }).then(function (res) {
                    if (res.code === 200) {
                        toast(res.msg || '已更新', 'ok');
                        setTimeout(function () { location.reload(); }, 650);
                    } else {
                        toast(res.msg || '操作失败', 'err');
                    }
                });
            });
        });
    }

    /* ==================== 编辑器辅助 ==================== */
    function initEditor() {
        var ta = $('textarea.editor');
        if (!ta) return;

        // 页面引入了 Vditor（blog-edit.html）就走所见即所得编辑器，
        // 其他页面（如留言、分类）没有 Vditor 脚本，继续用纯 textarea
        if (window.Vditor && ta.getAttribute('data-vditor') === '1') {
            initVditorEditor(ta);
            return;
        }

        // Tab 键插入缩进而不是跳走
        ta.addEventListener('keydown', function (e) {
            if (e.key === 'Tab') {
                e.preventDefault();
                var s = ta.selectionStart, en = ta.selectionEnd;
                ta.value = ta.value.substring(0, s) + '    ' + ta.value.substring(en);
                ta.selectionStart = ta.selectionEnd = s + 4;
            }
        });

        // 自动保存草稿，防止误关页面丢内容
        var key = 'miguang-draft-' + (ta.getAttribute('data-draft') || 'new');
        var saved = localStorage.getItem(key);
        if (saved && !ta.value.trim()) {
            if (confirm('检测到上次未保存的草稿，需要恢复吗？')) {
                ta.value = saved;
            } else {
                localStorage.removeItem(key);
            }
        }
        setInterval(function () {
            if (ta.value.trim()) localStorage.setItem(key, ta.value);
        }, 8000);

        var form = ta.closest('form');
        if (form) {
            form.addEventListener('submit', function () { localStorage.removeItem(key); });
        }

        // 字数统计
        var counter = document.createElement('div');
        counter.style.cssText = 'font-size:12px;color:#a0a8b3;text-align:right;margin-top:6px;';
        ta.parentNode.appendChild(counter);
        function count() {
            counter.textContent = '正文 ' + ta.value.length + ' 字';
        }
        ta.addEventListener('input', count);
        count();
    }

    /* ==================== Vditor 所见即所得编辑器（blog-edit） ==================== */

    function initVditorEditor(ta) {
        var key = 'miguang-draft-' + (ta.getAttribute('data-draft') || 'new');
        var initValue = ta.value;
        var saved = localStorage.getItem(key);
        if (saved && !ta.value.trim()) {
            if (confirm('检测到上次未保存的草稿，需要恢复吗？')) {
                initValue = saved;
            } else {
                localStorage.removeItem(key);
            }
        }

        // textarea 退化为纯数据载体，由 vditor 在提交时回写
        ta.style.display = 'none';
        ta.required = false;
        var div = document.createElement('div');
        ta.parentNode.insertBefore(div, ta);

        var counter = document.createElement('div');
        counter.style.cssText = 'font-size:12px;color:#a0a8b3;text-align:right;margin-top:6px;';
        ta.parentNode.appendChild(counter);

        var vditor = new Vditor(div, {
            cdn: '/lib/vditor',          // 本地化：lute/icons/i18n/highlight 全走本站，不依赖外网
            mode: 'wysiwyg',
            lang: 'zh_CN',
            value: initValue,
            height: 520,
            cache: { enable: false },
            placeholder: '从这里开始写作…支持 Markdown 与富文本，直接粘贴图片即可上传',
            upload: {
                url: ADMIN_BASE + '/upload',
                fieldName: 'file',
                headers: { 'X-CSRF-Token': CSRF_TOKEN },
                filename: function (name) {
                    return name.replace(/[^\w.\-\u4e00-\u9fa5]/g, '-') || 'image';
                },
                // 把后端 Result{code,data.url} 适配成 vditor 要求的 {code,data.succMap}
                format: function (files, responseText) {
                    var res = {};
                    try { res = JSON.parse(responseText); } catch (e) { /* 忽略 */ }
                    if (res.code === 200 && res.data && res.data.url) {
                        var name = res.data.name || 'image.png';
                        var succ = {};
                        succ[name] = res.data.url;
                        return JSON.stringify({ msg: '', code: 0, data: { errFiles: [], succMap: succ } });
                    }
                    toast(res.msg || '图片上传失败', 'err');
                    return JSON.stringify({ msg: res.msg || '上传失败', code: -1, data: { errFiles: [] } });
                }
            },
            after: function () {
                counter.textContent = '正文 ' + vditor.getHTML().length + ' 字';
            }
        });

        setInterval(function () {
            if (vditor.vditor && vditor.getValue) {
                var v = vditor.getValue();
                if (v && v.replace(/<[^>]*>/g, '').trim()) {
                    localStorage.setItem(key, v);
                }
            }
        }, 8000);

        var form = ta.closest('form');
        if (form) {
            form.addEventListener('submit', function () {
                if (vditor.getValue) {
                    ta.value = vditor.getHTML();
                }
                localStorage.removeItem(key);
            });
        }
    }

    /* ==================== 锁定 / 解锁（个人资料） ==================== */
    function initPwdToggle() {
        $$('[data-pwd-toggle]').forEach(function (btn) {
            btn.addEventListener('click', function () {
                var t = document.querySelector(btn.getAttribute('data-pwd-toggle'));
                if (t) t.type = t.type === 'password' ? 'text' : 'password';
            });
        });
    }

    /* ==================== 初始化 ==================== */
    document.addEventListener('DOMContentLoaded', function () {
        initSide();
        initModal();
        initDelete();
        initEdit();
        initUpload();
        initAjaxForm();
        initReply();
        initToggleRecommend();
        initEditor();
        initPwdToggle();
    });

})();
