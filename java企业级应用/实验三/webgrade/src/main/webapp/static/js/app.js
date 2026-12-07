/* ============================================================
 * webgrade 前端公共脚本：CSRF 注入 / 通用 fetch / toast / 主题切换
 * ============================================================ */
(function () {
    'use strict';

    // ---------- Modal 提升到 body 顶层 ----------
    // JSP 把 .modal 写在 .wg-content 内部，而 .wg-content 的入场动画（wgFadeUp 的 transform
    // 在 fill 阶段仍生效）会创建层叠上下文，使 modal 自身的 z-index 1055 被隔离在
    // .wg-content 的 auto 层级内；bootstrap 插入到 body 的 .modal-backdrop（z-index 1050）
    // 因此总是压过弹窗，点击全被遮罩拦截 —— 这就是"点编辑后页面卡死"的根因。
    // Bootstrap 官方要求 modal 必须放在 body 顶层，这里统一搬移一次。
    function wgHoistModals() {
        document.querySelectorAll('.modal').forEach(function (m) {
            if (m.parentElement !== document.body) { document.body.appendChild(m); }
        });
    }
    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', wgHoistModals);
    } else {
        wgHoistModals();
    }

    // ---------- CSRF：从 meta 读 token，写请求统一带 header ----------
    window.csrfToken = function () {
        var m = document.querySelector('meta[name="_csrf"]');
        return m ? m.getAttribute('content') : '';
    };

    window.csrfHeaders = function () {
        return { 'X-CSRF-Token': csrfToken(), 'X-Requested-With': 'XMLHttpRequest' };
    };

    // ---------- 通用 fetch：JSON 请求与统一错误处理 ----------
    window.apiGet = async function (url) {
        const resp = await fetch(url, { headers: csrfHeaders() });
        if (resp.status === 401) { location.href = ctxPath + '/login'; throw new Error('请先登录'); }
        const data = await resp.json();
        if (!resp.ok || data.ok === false) { throw new Error(data.msg || ('请求失败 ' + resp.status)); }
        return data;
    };

    window.apiPost = async function (url, body) {
        const resp = await fetch(url, {
            method: 'POST',
            headers: Object.assign({ 'Content-Type': 'application/json' }, csrfHeaders()),
            body: JSON.stringify(body || {})
        });
        if (resp.status === 401) { location.href = ctxPath + '/login'; throw new Error('请先登录'); }
        const data = await resp.json().catch(() => ({}));
        if (!resp.ok || data.ok === false) { throw new Error(data.msg || ('请求失败 ' + resp.status)); }
        return data;
    };

    // ---------- toast ----------
    window.wgToast = function (msg, type) {
        let box = document.getElementById('wg-toast-box');
        if (!box) {
            box = document.createElement('div');
            box.id = 'wg-toast-box';
            box.style.cssText = 'position:fixed;top:16px;right:16px;z-index:2000;display:flex;flex-direction:column;gap:8px;';
            document.body.appendChild(box);
        }
        const el = document.createElement('div');
        var bg = { success: 'success', error: 'danger', warn: 'warning', info: 'primary' }[type || 'info'] || 'primary';
        el.className = 'alert alert-' + bg + ' shadow-sm mb-0 py-2 px-3';
        el.style.minWidth = '260px';
        el.style.fontSize = '.88rem';
        el.textContent = msg;
        box.appendChild(el);
        setTimeout(function () { el.remove(); }, 3200);
    };

    // ---------- 主题切换（Bootstrap 5.3 data-bs-theme） ----------
    window.wgToggleTheme = function () {
        var cur = localStorage.getItem('webgrade-theme') || 'light';
        var next = cur === 'light' ? 'dark' : 'light';
        document.documentElement.setAttribute('data-bs-theme', next);
        localStorage.setItem('webgrade-theme', next);
    };

    document.addEventListener('DOMContentLoaded', function () {
        var saved = localStorage.getItem('webgrade-theme');
        if (saved) { document.documentElement.setAttribute('data-bs-theme', saved); }

        // ---------- 侧栏高亮兜底 ----------
        // header.jsp 用 fn:startsWith(curPath, item.path) 单向前缀匹配，个别页面路径与
        // 菜单项互不为前缀（如 /my/score 与 /my/scores）时当前项永不亮（评审：激活态缺失）。
        // 这里按“页面路径以菜单项为前缀”的最长匹配重算一次；JSP 已正确高亮时保持不变。
        var menuLinks = document.querySelectorAll('.wg-menu a.item[href]');
        if (menuLinks.length) {
            var ctxBase = (typeof ctxPath === 'string' && ctxPath) ? ctxPath : '';
            var cur = location.pathname;
            if (ctxBase && cur.indexOf(ctxBase) === 0) cur = cur.slice(ctxBase.length) || '/';
            var best = null, bestLen = -1;
            menuLinks.forEach(function (a) {
                var p = a.getAttribute('href') || '';
                if (ctxBase && p.indexOf(ctxBase) === 0) p = p.slice(ctxBase.length);
                if (!p || p === '#') return;
                if (cur === p || cur.indexOf(p) === 0) {
                    if (p.length > bestLen) { best = a; bestLen = p.length; }
                }
            });
            if (best && !best.classList.contains('active')) {
                document.querySelectorAll('.wg-menu a.item.active').forEach(function (a) {
                    a.classList.remove('active');
                });
                best.classList.add('active');
            }
            // 激活项在侧栏折叠区以下时滚动到可视区（评审：s06/s21 激活项不可见）
            var curActive = document.querySelector('.wg-menu a.item.active');
            if (curActive && curActive.scrollIntoView) {
                curActive.scrollIntoView({ block: 'nearest' });
            }
        }

        // 通用确认删除：.wg-confirm 表单
        document.querySelectorAll('form.wg-confirm').forEach(function (f) {
            f.addEventListener('submit', function (e) {
                if (!confirm(f.getAttribute('data-msg') || '确认执行该操作？')) {
                    e.preventDefault();
                }
            });
        });

        // 通知未读数轮询（顶栏红点）
        if (document.getElementById('notifyBadge')) {
            var refreshUnread = function () {
                fetch(ctxPath + '/notifications?act=apiUnread', { headers: csrfHeaders() })
                    .then(function (r) { return r.json(); })
                    .then(function (d) {
                        var b = document.getElementById('notifyBadge');
                        if (!b) return;
                        if (d.unread > 0) {
                            b.textContent = d.unread > 99 ? '99+' : d.unread;
                            b.classList.remove('d-none');
                        } else {
                            b.classList.add('d-none');
                        }
                    })
                    .catch(function () { /* 静默 */ });
            };
            refreshUnread();
            setInterval(refreshUnread, 30000);
        }
    });

    // ---------- 顶部页面加载进度条 ----------
    var bar = document.getElementById('wgTopbar_progress');
    function wgBarStart() {
        if (!bar) return;
        bar.style.transition = 'none';
        bar.style.width = '0';
        void bar.offsetWidth;              // 重置回流
        bar.classList.add('wg-on');
        bar.style.transition = 'width .3s cubic-bezier(.4,0,.2,1)';
        bar.style.width = '72%';
    }
    function wgBarDone() {
        if (!bar) return;
        bar.style.width = '100%';
        setTimeout(function () {
            bar.classList.remove('wg-on');
            bar.style.width = '0';
        }, 350);
    }
    // 首次进入页面：短促进度反馈
    window.addEventListener('DOMContentLoaded', function () {
        wgBarStart();
        setTimeout(wgBarDone, 260);
    });
    // fetch 封装自动带进度条
    var _apiGet = window.apiGet, _apiPost = window.apiPost;
    window.apiGet = function (u) { wgBarStart(); return _apiGet(u).finally(wgBarDone); };
    window.apiPost = function (u, b) { wgBarStart(); return _apiPost(u, b).finally(wgBarDone); };

    // ---------- 表单提交按钮 loading 态（防双击 + 视觉反馈） ----------
    document.addEventListener('submit', function (e) {
        var btn = e.target.querySelector('button[type="submit"], button:not([type])');
        if (btn && !btn.classList.contains('wg-loading')) {
            btn.classList.add('wg-loading');
            btn.disabled = true;
            var html = btn.innerHTML;
            btn.innerHTML = '<span class="wg-spin"></span>' + html;
            // PRG 页面会跳转；保险起见 6s 后恢复（如校验失败留在本页）
            setTimeout(function () {
                btn.classList.remove('wg-loading');
                btn.disabled = false;
                btn.innerHTML = html;
            }, 6000);
        }
    }, true);

    // ---------- 指标卡数字 CountUp（Tabler 1.6 同款交互） ----------
    function countUp(el) {
        if (el.dataset.counted) return;
        el.dataset.counted = '1';
        var raw = (el.textContent || '').trim();
        var num = parseFloat(raw.replace(/,/g, ''));
        if (isNaN(num) || raw === '') return;
        var isPct = raw.indexOf('%') >= 0;
        var numPart = isPct ? raw.slice(0, -1) : raw;
        num = parseFloat(numPart);
        if (isNaN(num)) return;
        var decimals = (numPart.split('.')[1] || '').length;
        var dur = 700, t0 = null;
        function step(t) {
            if (!t0) t0 = t;
            var p = Math.min((t - t0) / dur, 1);
            var eased = 1 - Math.pow(1 - p, 3);        // easeOutCubic
            el.textContent = (num * eased).toFixed(decimals) + (isPct ? '%' : '');
            if (p < 1) requestAnimationFrame(step);
            else el.textContent = raw;
        }
        el.textContent = (0).toFixed(decimals) + (isPct ? '%' : '');
        requestAnimationFrame(step);
    }
    // 全局入口：服务端渲染与 fetch 动态渲染的卡片都调用
    window.wgCountUpAll = function (root) {
        (root || document).querySelectorAll('.wg-stat .num').forEach(countUp);
    };
    window.addEventListener('DOMContentLoaded', function () {
        setTimeout(function () { window.wgCountUpAll(); }, 60);
    });

    // ---------- ECharts 统一主题（Tabler 色板对齐 + 数字等宽字体栈） ----------
    // 字体栈技巧：Consolas/Menlo 排最前 → 数字与拉丁字符等宽；中文自动回退雅黑/苹方不乱码
    document.addEventListener('DOMContentLoaded', function () {
        if (typeof echarts === 'undefined') return;
        echarts.registerTheme('wg', {
            color: ['#206bc4', '#2fb344', '#f76707', '#6741d9', '#e03131', '#0ca678', '#f59f00', '#d6396c', '#4299e1', '#12b886'],
            backgroundColor: 'transparent',
            textStyle: { fontFamily: "'Consolas', 'Menlo', 'PingFang SC', 'Microsoft YaHei', system-ui, sans-serif" },
            title: { textStyle: { fontSize: 14, fontWeight: 600, color: '#334155' } },
            legend: {
                icon: 'roundRect', itemWidth: 14, itemHeight: 8, itemGap: 16,
                textStyle: { color: '#64748b', fontSize: 12 }
            },
            tooltip: {
                borderWidth: 1, borderColor: 'rgba(148,163,184,.35)', padding: [8, 12],
                textStyle: { color: '#1e293b', fontSize: 12 },
                extraCssText: 'border-radius:8px;box-shadow:0 6px 20px rgba(15,23,42,.14);'
            },
            categoryAxis: {
                axisLine: { lineStyle: { color: '#94a3b8' } },
                axisTick: { show: false },
                axisLabel: { color: '#64748b', fontSize: 12 }
            },
            valueAxis: {
                axisLine: { show: false },
                axisTick: { show: false },
                axisLabel: { color: '#64748b', fontSize: 12 },
                splitLine: { lineStyle: { color: 'rgba(134,142,150,.25)', type: 'dashed' } }
            }
        });
    });

    // ---------- wgChart：图表公共函数库（渐变 / 发光 / 空态 / 动画节奏 / 实例复用） ----------
    // 约定：所有页面统一 wgChart.init(el) 初始化（内部固定 echarts.init(el, 'wg') 主题），
    // 动画统一 150~250ms 节奏，空数据统一 wgChart.empty 占位。
    window.wgChart = {
        /* 动画节奏常量（入场 220ms / 更新 180ms） */
        ANIM: { enter: 220, update: 180, easing: 'cubicOut' },
        /* 统一动画参数，直接展开进 option 顶层 */
        anim: function () {
            return {
                animationDuration: 220,
                animationDurationUpdate: 180,
                animationEasing: 'cubicOut',
                animationEasingUpdate: 'cubicOut'
            };
        },
        /* 纵向线性渐变：柱体 / 发光柱 */
        vGrad: function (top, bottom) {
            return new echarts.graphic.LinearGradient(0, 0, 0, 1,
                [{ offset: 0, color: top }, { offset: 1, color: bottom }]);
        },
        /* 横向线性渐变：横向条形 */
        hGrad: function (left, right) {
            return new echarts.graphic.LinearGradient(0, 0, 1, 0,
                [{ offset: 0, color: left }, { offset: 1, color: right }]);
        },
        /* 径向渐变：雷达面积 / 环形图中心光晕 */
        rGrad: function (inner, outer) {
            return new echarts.graphic.RadialGradient(0.5, 0.5, 1,
                [{ offset: 0, color: inner }, { offset: 1, color: outer }]);
        },
        /* 由主色派生渐隐面积（折线图 areaStyle：origin 渐隐到底部透明） */
        areaGrad: function (hex, fromAlpha) {
            return new echarts.graphic.LinearGradient(0, 0, 0, 1, [
                { offset: 0, color: echarts.color.modifyAlpha(hex, fromAlpha == null ? 0.32 : fromAlpha) },
                { offset: 1, color: echarts.color.modifyAlpha(hex, 0.02) }
            ]);
        },
        /* 发光线条样式（深色大屏高亮曲线） */
        glow: function (color, width, blur) {
            return { color: color, width: width || 3, shadowColor: color,
                     shadowBlur: blur || 12, shadowOffsetY: 4 };
        },
        /* 实例复用：容器已挂实例则直接返回（重复刷新不重复 init，避免内存泄漏） */
        init: function (el) {
            if (!el || typeof echarts === 'undefined') return null;
            var inst = echarts.getInstanceByDom(el);
            return inst || echarts.init(el, 'wg');
        },
        /* 空数据占位提示（覆盖在图表容器上，pointer-events 不挡 tooltip） */
        empty: function (el, msg) {
            if (!el) return;
            window.wgChart.clearEmpty(el);
            el.style.position = 'relative';
            var tip = document.createElement('div');
            tip.className = 'wg-chart-empty';
            tip.style.cssText = 'position:absolute;left:0;right:0;top:0;bottom:0;display:flex;'
                + 'align-items:center;justify-content:center;gap:8px;color:#94a3b8;'
                + 'font-size:13px;pointer-events:none;z-index:5;';
            tip.innerHTML = '<i class="ti ti-chart-bar" style="font-size:22px;opacity:.55;"></i><span>' + msg + '</span>';
            el.appendChild(tip);
        },
        /* 清除空态占位 */
        clearEmpty: function (el) {
            if (!el) return;
            var old = el.querySelector('.wg-chart-empty');
            if (old && old.parentNode) old.parentNode.removeChild(old);
        },
        /* 批量自适应窗口缩放 */
        autoResize: function (charts) {
            window.addEventListener('resize', function () {
                for (var i = 0; i < charts.length; i++) { if (charts[i]) charts[i].resize(); }
            });
        }
    };
})();
