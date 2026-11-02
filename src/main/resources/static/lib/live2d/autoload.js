/*!
 * 觅光 · Live2D 看板娘本地化加载脚本
 *
 * 参考来源：stevenjoezhang/live2d-widget v1（MIT License）
 * 原版 autoload.js 的 live2d_path / cdnPath 指向 jsdelivr CDN，
 * 国内访问不稳且断网就没了。这里全部改成站内相对路径：
 *   - 组件本体：/lib/live2d/
 *   - 模型仓库：/lib/live2d/cdn/（复刻 fghrsh/live2d_api 的目录结构，只保留 Pio 与 Tia）
 * 这样整个看板娘不依赖任何外网请求。
 */
(function () {
    'use strict';

    // 站内绝对路径，注意结尾要有斜杠
    var LIVE2D_PATH = '/lib/live2d/';

    // 小屏不加载，省流量也避免挡内容
    if (window.screen.width < 768) {
        return;
    }

    function loadResource(url, type) {
        return new Promise(function (resolve, reject) {
            var tag;
            if (type === 'css') {
                tag = document.createElement('link');
                tag.rel = 'stylesheet';
                tag.href = url;
            } else {
                tag = document.createElement('script');
                tag.type = 'module';       // v1 的 waifu-tips.js 是 ES Module
                tag.src = url;
            }
            tag.onload = function () { resolve(url); };
            tag.onerror = function () { reject(url); };
            document.head.appendChild(tag);
        });
    }

    // 避免贴图跨域导致 canvas 污染
    var OriginalImage = window.Image;
    window.Image = function () {
        var img = new OriginalImage(...arguments);
        img.crossOrigin = 'anonymous';
        return img;
    };
    window.Image.prototype = OriginalImage.prototype;

    var messages = [
        ['', '博主又去写 Bug 了，我先替他看会儿店 ~'],
        ['', '记得给文章点个赞再走呀'],
        ['', '这里是「觅光」，于暗夜里觅微光'],
        ['', '有兴趣的话，去留言板聊两句？'],
        ['', '把鼠标移到我的头上试试'],
        ['', '你知道吗？这个博客是 SpringBoot 写的'],
        ['', '点击左下角的图标可以换模型哦']
    ];

    Promise.all([
        loadResource(LIVE2D_PATH + 'waifu.css', 'css'),
        loadResource(LIVE2D_PATH + 'waifu-tips.js', 'js')
    ]).then(function () {
        if (typeof window.initWidget !== 'function') {
            console.warn('[觅光] Live2D 组件未初始化成功，已跳过看板娘');
            return;
        }
        window.initWidget({
            waifuPath: LIVE2D_PATH + 'waifu-tips.json',
            // 关键：指向站内模型仓库，而不是 jsdelivr
            cdnPath: LIVE2D_PATH + 'cdn/',
            cubism2Path: LIVE2D_PATH + 'live2d.min.js',
            cubism5Path: LIVE2D_PATH + 'live2d.min.js',
            tools: ['hitokoto', 'switch-model', 'switch-texture', 'photo', 'info', 'quit'],
            logLevel: 'warn',
            drag: false
        });
    }).catch(function (e) {
        console.warn('[觅光] Live2D 资源加载失败：', e);
    });
})();
