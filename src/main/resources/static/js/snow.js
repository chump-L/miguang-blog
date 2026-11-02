/*!
 * 觅光 · 飘落粒子特效
 * 参考博客里"细雪纷飞"的做法，用 canvas 自己实现，不引第三方库。
 * 支持 snow（雪）/ petal（花瓣）/ gold（光尘）三种模式，配色跟随站点主题。
 */
(function (global) {
    'use strict';

    var DEFAULTS = {
        el: null,                 // 挂载容器，默认 body
        mode: 'gold',             // snow | petal | gold
        count: 90,                // 粒子数量（按屏幕面积自动缩放）
        speed: 1,                 // 整体速度倍率
        wind: 0.35,               // 横向风力
        size: [1.6, 4.6],         // 粒子半径范围
        opacity: [0.25, 0.75],    // 透明度范围
        interactive: true         // 鼠标靠近时轻轻推开
    };

    var PALETTE = {
        snow: ['255,255,255', '235,244,255', '214,232,255'],
        petal: ['255,214,222', '255,190,205', '250,226,232'],
        gold: ['230,176,84', '255,214,140', '207,147,48', '255,236,200']
    };

    function Rand(min, max) {
        return min + Math.random() * (max - min);
    }

    function Particle(w, h, opt) {
        this.reset(w, h, opt, true);
    }

    Particle.prototype.reset = function (w, h, opt, initial) {
        var colors = PALETTE[opt.mode] || PALETTE.gold;
        this.x = Math.random() * w;
        this.y = initial ? Math.random() * h : Rand(-60, -10);
        this.r = Rand(opt.size[0], opt.size[1]);
        this.vy = Rand(0.35, 1.15) * opt.speed * (opt.mode === 'snow' ? 1 : 1.35);
        this.vx = Rand(-0.25, 0.25) * opt.speed;
        this.swing = Rand(0.4, 1.5);           // 左右摆动幅度
        this.phase = Math.random() * Math.PI * 2;
        this.phaseSpeed = Rand(0.008, 0.026);
        this.alpha = Rand(opt.opacity[0], opt.opacity[1]);
        this.color = colors[(Math.random() * colors.length) | 0];
        this.px = 0;
        this.py = 0;
    };

    Particle.prototype.update = function (w, h, opt, mx, my) {
        this.phase += this.phaseSpeed;
        this.x += this.vx + Math.sin(this.phase) * this.swing + opt.wind * 0.3;
        this.y += this.vy;

        // 鼠标斥力：粒子被人挡住会绕开
        if (opt.interactive && mx !== null) {
            var dx = this.x - mx, dy = this.y - my;
            var d2 = dx * dx + dy * dy;
            if (d2 < 13000 && d2 > 1) {
                var f = (1 - d2 / 13000) * 1.5;
                var d = Math.sqrt(d2);
                this.x += (dx / d) * f;
                this.y += (dy / d) * f;
            }
        }

        if (this.y - this.r > h + 20 || this.x < -80 || this.x > w + 80) {
            this.reset(w, h, opt, false);
        }
    };

    Particle.prototype.draw = function (ctx) {
        ctx.beginPath();
        ctx.globalAlpha = this.alpha;
        ctx.fillStyle = 'rgb(' + this.color + ')';
        ctx.arc(this.x, this.y, this.r, 0, Math.PI * 2);
        ctx.fill();
    };

    function Snow(options) {
        this.opt = {};
        for (var k in DEFAULTS) {
            if (DEFAULTS.hasOwnProperty(k)) {
                this.opt[k] = options && options[k] !== undefined ? options[k] : DEFAULTS[k];
            }
        }
        this.canvas = document.createElement('canvas');
        this.canvas.id = 'snow-canvas';
        this.ctx = this.canvas.getContext('2d');
        (this.opt.el || document.body).appendChild(this.canvas);

        this.particles = [];
        this.mouse = { x: null, y: null };
        this.running = false;
        this.raf = null;

        this.resize();
        this.build();
        this.bind();

        // 尊重用户的"减少动效"偏好
        var reduce = global.matchMedia && global.matchMedia('(prefers-reduced-motion: reduce)').matches;
        if (!reduce) {
            this.start();
        }
    }

    Snow.prototype.bind = function () {
        var self = this;
        this._onResize = function () {
            self.resize();
            self.build();
        };
        this._onMove = function (e) {
            self.mouse.x = e.clientX;
            self.mouse.y = e.clientY;
        };
        this._onLeave = function () {
            self.mouse.x = null;
            self.mouse.y = null;
        };
        global.addEventListener('resize', this._onResize);
        global.addEventListener('mousemove', this._onMove, { passive: true });
        global.addEventListener('mouseleave', this._onLeave);

        // 标签页切到后台就停，省电
        document.addEventListener('visibilitychange', function () {
            if (document.hidden) {
                self.stop();
            } else if (!self.reduced) {
                self.start();
            }
        });
    };

    Snow.prototype.resize = function () {
        var dpr = global.devicePixelRatio || 1;
        this.w = global.innerWidth;
        this.h = global.innerHeight;
        this.canvas.width = this.w * dpr;
        this.canvas.height = this.h * dpr;
        this.canvas.style.width = this.w + 'px';
        this.canvas.style.height = this.h + 'px';
        this.ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    };

    /** 粒子数按屏幕面积缩放，小屏不至于糊成一片 */
    Snow.prototype.build = function () {
        var base = this.opt.count;
        var scale = Math.min(1.35, Math.max(0.42, (this.w * this.h) / (1440 * 860)));
        var n = Math.round(base * scale);
        this.particles = [];
        for (var i = 0; i < n; i++) {
            this.particles.push(new Particle(this.w, this.h, this.opt));
        }
    };

    Snow.prototype.loop = function () {
        var self = this;
        var ctx = this.ctx;
        ctx.clearRect(0, 0, this.w, this.h);

        var mx = this.mouse.x, my = this.mouse.y;
        for (var i = 0; i < this.particles.length; i++) {
            var p = this.particles[i];
            p.update(this.w, this.h, this.opt, mx, my);
            p.draw(ctx);
        }
        ctx.globalAlpha = 1;

        this.raf = global.requestAnimationFrame(function () {
            self.loop();
        });
    };

    Snow.prototype.start = function () {
        if (this.running) return;
        this.running = true;
        this.loop();
    };

    Snow.prototype.stop = function () {
        this.running = false;
        if (this.raf) {
            global.cancelAnimationFrame(this.raf);
            this.raf = null;
        }
    };

    Snow.prototype.destroy = function () {
        this.stop();
        global.removeEventListener('resize', this._onResize);
        global.removeEventListener('mousemove', this._onMove);
        global.removeEventListener('mouseleave', this._onLeave);
        if (this.canvas.parentNode) {
            this.canvas.parentNode.removeChild(this.canvas);
        }
    };

    global.MiguangSnow = Snow;

    // 自动初始化：<body data-snow="gold"> 即可启用
    document.addEventListener('DOMContentLoaded', function () {
        var mode = document.body.getAttribute('data-snow');
        if (mode === 'off' || mode === 'false') {
            return;
        }
        global.snowEffect = new Snow({
            mode: mode || 'gold',
            count: 90,
            speed: 1,
            wind: 0.35
        });
    });

})(window);
