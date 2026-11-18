#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
实验四报告截图脚本（shots.py）
================================

为实验四报告拍摄系统截图：
  * 8081（验证码开启）：登录页全貌 + 验证码元素图
  * 8080（验证码关闭）：admin / t001 / s001 三角色业务页面
  * Swagger / Actuator 走 CDP Network.setExtraHTTPHeaders 注入 admin Bearer

导航方式说明（重要）：
  历史问题：应用登录后首屏 redirect 链存在动态路由竞态（ensureRoutes 在导航守卫内
  addRoute，redirect 链上的后续导航仍按旧路由表解析，落到 404 占位页）。
  重拍轮（缺陷 2 已修复）：登录 redirect 修复后直达真实页面；页面间一律走 SPA 软导航
  （router.push，与点击侧边栏菜单等效），不做整页重载；/login 与 Swagger/Actuator
  （非 SPA 路由）仍用 driver.get。

运行环境：Windows + Python 3.11 + selenium 4.53 + Edge 157。
窗口 1366 宽；MainLayout 内页面用 fit_full 把窗口高度撑到内容高实现"全页截图"
（修复视口截图页尾被切），登录页/大屏为 100vh 视口页保持 850 高；
每张截图失败自动重试一次，仍失败记 FAILURES 继续。
用法：python shots.py
"""

import base64
import json
import os
import sys
import time
import traceback
import urllib.request

# 幂等设置标准输出编码（reconfigure 就地修改，避免重复包装 TextIOWrapper 关闭底层缓冲）
try:
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    sys.stderr.reconfigure(encoding='utf-8', errors='replace')
except Exception:
    pass

from selenium import webdriver
from selenium.webdriver.common.by import By
from selenium.webdriver.common.keys import Keys
from selenium.webdriver.edge.options import Options as EdgeOptions
from selenium.webdriver.edge.service import Service as EdgeService
from selenium.webdriver.support import expected_conditions as EC
from selenium.webdriver.support.ui import WebDriverWait

# ---------------------------------------------------------------- 常量
ROOT = r'E:\严浩睿的珍藏学习资料\java企业级应用\实验四'
OUT = os.path.join(ROOT, 'report', 'figs', 'screens')
B8080 = 'http://localhost:8080'
B8081 = 'http://localhost:8081'
FIXTURE = os.path.join(ROOT, 'gradeboot', 'test', 'fixtures', 'score-import-sample.xlsx')

os.makedirs(OUT, exist_ok=True)

RESULTS = []   # (name, ok, size_bytes, note)
FAILURES = []  # (name, reason)

# ---------------------------------------------------------------- 驱动


def _edge_driver_path():
    """优先使用本地缓存的 msedgedriver（避免联网下载）；找不到则交给 Selenium Manager。"""
    cache = os.path.join(os.path.expanduser('~'), '.cache', 'selenium', 'msedgedriver', 'win64')
    if os.path.isdir(cache):
        best = None
        for name in os.listdir(cache):
            exe = os.path.join(cache, name, 'msedgedriver.exe')
            if os.path.exists(exe):
                if best is None or name > best[0]:
                    best = (name, exe)
        if best:
            return best[1]
    return None


def new_driver(width=1366, height=850):
    opts = EdgeOptions()
    # 排除 enable-logging 开关（任务要求）：去掉 USB/json 控制台噪音
    opts.add_experimental_option('excludeSwitches', ['enable-logging'])
    opts.add_argument('--window-size=%d,%d' % (width, height))
    opts.add_argument('--lang=zh-CN')
    path = _edge_driver_path()
    if path:
        drv = webdriver.Edge(service=EdgeService(executable_path=path), options=opts)
    else:
        drv = webdriver.Edge(options=opts)
    drv.set_window_size(width, height)
    return drv


# ---------------------------------------------------------------- 基础助手


def wait_css(d, css, timeout=20):
    return WebDriverWait(d, timeout).until(EC.visibility_of_element_located((By.CSS_SELECTOR, css)))


def wait_css_all(d, css, timeout=20):
    return WebDriverWait(d, timeout).until(EC.presence_of_all_elements_located((By.CSS_SELECTOR, css)))


def click_text(d, text, timeout=15):
    """点击包含指定文字的 button（normalize-space 容忍前后空白）。"""
    btn = WebDriverWait(d, timeout).until(
        EC.element_to_be_clickable((By.XPATH, '//button[contains(normalize-space(.), "%s")]' % text)))
    btn.click()
    return btn


def softnav(d, path):
    """SPA 软导航（router.push，等效点击侧边栏菜单）；同路径先绕道避免判重跳过。"""
    cur = d.execute_script(
        "const a=document.querySelector('#app').__vue_app__;"
        "return a ? a.config.globalProperties.$router.currentRoute.value.path : null")
    if cur == path:
        d.execute_script(
            "const a=document.querySelector('#app').__vue_app__;"
            "a.config.globalProperties.$router.replace('/profile');")
        time.sleep(0.7)
    d.execute_script(
        "const a=document.querySelector('#app').__vue_app__;"
        "a.config.globalProperties.$router.push(%s);" % json.dumps(path))
    time.sleep(0.4)


def crud_query(d, page_css, timeout=25):
    """CrudTable 列表页：等页面挂载 -> 等表格行渲染（数据由组件 onMounted 自动加载）。

    重拍轮更新（缺陷 4 已修复）：源码 CrudTable.vue onMounted 现为
    `if (!props.lazy) search()`，进入列表页即自动查询，无需用户点「查询」。
    原逻辑（备份注释）：wait_css(d, page_css, timeout) + time.sleep(0.3) +
    click_text(d, '查询') —— 修复前组件无初始加载，必须点查询才有数据。"""
    wait_css(d, page_css, timeout)
    wait_css_all(d, page_css + ' .crud-table tbody tr', timeout)


def select_class(d, keyword):
    """班次下拉按关键字选择（修正 ?classId= 深链时 number/string 不匹配只显示裸 id 的问题）。"""
    d.find_element(By.CSS_SELECTOR, '.class-select .el-select__wrapper').click()
    opt = WebDriverWait(d, 10).until(EC.element_to_be_clickable(
        (By.XPATH, '//li[contains(@class,"el-select-dropdown__item")'
                   ' and contains(normalize-space(.), "%s")]' % keyword)))
    opt.click()
    time.sleep(1.2)


def shot(d, name, settle=1.2):
    """sleep 后保存视口截图，并记录尺寸。"""
    time.sleep(settle)
    path = os.path.join(OUT, name)
    d.save_screenshot(path)
    size = os.path.getsize(path)
    RESULTS.append((name, True, size, ''))
    print('[SHOT] %-28s %8.1f KB' % (name, size / 1024.0))
    return path


def fit_full(d, max_h=1900):
    """全页截图辅助（重拍轮新增）：用 CDP Emulation.setDeviceMetricsOverride 把
    渲染视口高度撑到 .layout-main 的内容高（+头部/内边距余量），使内部滚动容器
    不出现滚动条、整页入镜——修复"视口截图页尾被切"（仪表盘趋势图/统计分析
    雷达/成绩小结行均曾被截）。不用 set_window_size：headed 模式下窗口高度会被
    物理屏幕截住（实测请求 1360 只得到 921），CDP 视口模拟不受屏幕限制。
    超出 max_h 截断保护版面；登录页/大屏为 100vh 视口页不调用。
    视口变高会触发 window resize，ECharts 随之重绘。"""
    try:
        h = d.execute_script(
            "const m=document.querySelector('.layout-main');"
            "return m ? Math.ceil(m.scrollHeight) : document.documentElement.scrollHeight;")
    except Exception:
        h = 850
    h = min(max(int(h) + 110, 850), max_h)
    d.execute_cdp_cmd('Emulation.setDeviceMetricsOverride',
                      {'width': 1366, 'height': h, 'deviceScaleFactor': 1, 'mobile': False})
    time.sleep(0.6)


def capture(d, name, fn, settle=1.2, retries=1, element=False, fit=False):
    """执行 fn（导航+交互）后截图；失败重试一次，仍失败记 FAILURES。
    fit=True：fn 完成后先 fit_full 撑满内容高再截（全页截图）。
    element=True 时 fn 自行完成元素截图并落盘（capture 不再补视口截图，避免覆盖）。"""
    for attempt in range(retries + 1):
        try:
            fn()
            if element:
                path = os.path.join(OUT, name)
                if not os.path.exists(path):
                    raise IOError('元素截图文件未生成: %s' % path)
                size = os.path.getsize(path)
                RESULTS.append((name, True, size, '元素截图'))
                print('[SHOT] %-28s %8.1f KB (元素截图)' % (name, size / 1024.0))
                return True
            if fit:
                fit_full(d)
            shot(d, name, settle)
            return True
        except Exception as exc:  # noqa: BLE001
            tag = 'retry' if attempt < retries else 'FAIL'
            print('[%s] %s -> %r' % (tag, name, exc))
            if attempt >= retries:
                FAILURES.append((name, repr(exc)))
                RESULTS.append((name, False, 0, repr(exc)))
                return False
    return False


def login(d, user, pwd, base=B8080, land='/dashboard', land_sel='.dashboard-page .stat-card'):
    """登录助手：placeholder 定位 -> 点登录 -> 等 URL 离开 /login -> 等 ElMessage 消失
    -> 若未落在 land 则 SPA 软导航兜底并等待首屏元素。
    重拍轮更新（缺陷 2 已修复）：登录 redirect 修复后直达真实页面，不再落 404 占位页，
    故仅当当前路径不是 land 时才软导航。
    原逻辑（备份注释）：登录后一律 softnav(d, land) 逃逸登录后 404 态——
    修复前 redirect 链存在动态路由竞态，后续导航按旧路由表解析落 404。"""
    d.get(base + '/login')
    wait_css(d, 'input[placeholder="请输入用户名"]', 30)
    d.find_element(By.CSS_SELECTOR, 'input[placeholder="请输入用户名"]').send_keys(user)
    d.find_element(By.CSS_SELECTOR, 'input[placeholder="请输入密码"]').send_keys(pwd)
    d.find_element(By.CSS_SELECTOR, 'button.login-btn').click()
    WebDriverWait(d, 25).until(lambda x: '/login' not in x.current_url)
    WebDriverWait(d, 15).until(lambda x: not x.find_elements(By.CSS_SELECTOR, '.el-message'))
    cur = d.execute_script(
        "const a=document.querySelector('#app').__vue_app__;"
        "return a ? a.config.globalProperties.$router.currentRoute.value.path : null")
    if cur != land:
        softnav(d, land)
    if land_sel:
        wait_css(d, land_sel, 30)
    print('[login] %s @ %s -> %s' % (user, base, d.current_url))


def api_token(user, pwd, base=B8080):
    """直接调 POST /api/auth/login 拿 accessToken（8080 已关验证码）。"""
    req = urllib.request.Request(
        base + '/api/auth/login',
        data=json.dumps({'username': user, 'password': pwd}).encode('utf-8'),
        headers={'Content-Type': 'application/json'},
        method='POST')
    with urllib.request.urlopen(req, timeout=15) as resp:
        body = json.loads(resp.read().decode('utf-8'))
    token = body['data']['accessToken']
    print('[token] %s 长度 %d' % (user, len(token)))
    return token


def cdp_bearer(d, token):
    """CDP 注入 Authorization: Bearer <token>（Swagger/Actuator 受 rbac:metrics 保护）。
    注意：须先 Network.enable，否则 extra headers 不作用于导航请求（实测 Edge 157）。"""
    d.execute_cdp_cmd('Network.enable', {})
    d.execute_cdp_cmd('Network.setExtraHTTPHeaders',
                      {'headers': {'Authorization': 'Bearer ' + token}})
    print('[cdp] Network.enable + setExtraHTTPHeaders 已注入 bearer')


# ================================================================ 页面动作


# ---------- 8081 登录页 ----------
def act_login_page(d):
    d.get(B8081 + '/login')
    wait_css(d, 'input[placeholder="请输入用户名"]', 30)
    wait_css(d, 'img.captcha-img', 20)   # 验证码图就绪
    time.sleep(0.8)


def act_captcha_img(d):
    d.get(B8081 + '/login')
    wait_css(d, 'img.captcha-img', 30)
    time.sleep(0.5)


# ---------- admin：仪表盘 ----------
def act_dashboard(d):
    softnav(d, '/dashboard')
    wait_css(d, '.dashboard-page .stat-card', 25)
    wait_css(d, '.chart-trend canvas', 25)   # 近 7 日趋势折线画布


# ---------- admin：用户管理 ----------
def act_users(d):
    softnav(d, '/rbac/users')
    crud_query(d, '.users-page')
    wait_css_all(d, '.users-page .crud-table tbody tr', 25)
    time.sleep(0.6)


# ---------- admin：角色管理（分配权限对话框打开态） ----------
def act_roles_perm_dialog(d):
    softnav(d, '/rbac/roles')
    crud_query(d, '.roles-page')
    wait_css_all(d, '.roles-page .crud-table tbody tr', 25)
    row = d.find_element(By.CSS_SELECTOR, '.roles-page .crud-table tbody tr')
    btn = row.find_element(By.XPATH, './/button[contains(normalize-space(.), "分配权限")]')
    btn.click()
    wait_css(d, '.el-dialog .el-tree', 25)
    wait_css_all(d, '.el-dialog .el-tree-node', 25)
    time.sleep(0.8)


# ---------- admin：权限树 ----------
def act_permissions(d):
    softnav(d, '/rbac/permissions')
    crud_query(d, '.permissions-page')
    wait_css_all(d, '.permissions-page .crud-table tbody tr', 25)
    time.sleep(0.8)


# ---------- admin：审计日志（今天预设） ----------
def act_audits_today(d):
    softnav(d, '/rbac/audits')
    wait_css(d, '.audits-page', 25)
    click_text(d, '今天')              # 快捷预设即触发查询（preset=today）
    wait_css_all(d, '.audits-page .crud-table tbody tr', 25)
    time.sleep(1.2)


def class_label(d):
    """读取班次下拉当前显示文本。
    注意：该 el-select 为 filterable，选中文本渲染在 .el-select__selection 内
    （.el-select__selected-item.el-select__placeholder 的 span），
    直接取 .el-select__selected-item 会命中空 input-wrapper，必须取 selection。"""
    wait_css(d, '.class-select .el-select__selection', 20)
    return d.execute_script(
        "const e=document.querySelector('.class-select .el-select__selection');"
        "return e ? e.textContent.trim() : '';")


def ensure_class_label(d, keyword='数据库综合实验'):
    """读取班次下拉当前标签；深链修复后进页即显示班名。
    重拍轮更新（缺陷 5 已修复）：applyQueryClassId 现以 String(queryId) 赋值，
    ?classId=6 深链进入即显示「数据库综合实验-01班（…）」，无需手选。
    仅当标签异常（不含关键字）才兜底手选一次。
    原逻辑（备份注释）：无条件 select_class(d, '数据库综合实验') ——
    修复前 number/string 不匹配，深链只显示裸 id，必须手选让标签正常显示。"""
    label = class_label(d)
    if keyword not in label:
        select_class(d, keyword)
        wait_css_all(d, '.score-center-page .score-table tbody tr', 30)
        label = class_label(d)
    return label


# ---------- admin：成绩中心（CL240203 草稿可见） ----------
def act_score_center_class6(d):
    softnav(d, '/score/center?classId=6')
    wait_css_all(d, '.score-center-page .score-table tbody tr', 30)
    time.sleep(1.0)
    label = ensure_class_label(d)
    print('[check] 成绩中心当前班次：%s' % label)


# ---------- admin：行内编辑即存（草稿行期中输入 85 后失焦） ----------
def act_score_edit(d):
    softnav(d, '/score/center?classId=6')
    wait_css_all(d, '.score-center-page .score-table tbody tr', 30)
    ensure_class_label(d)
    time.sleep(0.8)
    row = d.find_element(By.XPATH, '//tr[contains(., "2024039522")]')  # 谢文博（草稿行）
    inputs = row.find_elements(By.CSS_SELECTOR, 'input.el-input__inner')
    cell = inputs[1]                       # 平时/期中/实验/期末 -> 期中
    cell.click()
    cell.send_keys(Keys.CONTROL + 'a')
    cell.send_keys('85')
    # 点击表格外空白处显式失焦（比 TAB 更明确），触发 PUT（编辑即存）
    d.find_element(By.CSS_SELECTOR, '.score-center-page .center-toolbar').click()
    time.sleep(2.0)                        # 等 PUT 回写（总分/等级后端重算）


# ---------- admin：Excel 导入进度面板 ----------
def act_import_progress(d):
    softnav(d, '/score/center?classId=6')
    wait_css_all(d, '.score-center-page .score-table tbody tr', 30)
    ensure_class_label(d)
    time.sleep(0.6)
    click_text(d, '导入 Excel')
    wait_css(d, '.import-uploader', 20)
    d.find_element(By.CSS_SELECTOR, '.import-uploader input[type="file"]').send_keys(FIXTURE)
    wait_css(d, '.selected-file', 20)      # 上传态：已选文件
    time.sleep(0.4)
    click_text(d, '开始导入')
    wait_css(d, '.progress-panel', 25)     # 进度面板出现
    time.sleep(3.4)                        # 让进度条/计数渲染完，且等任务完成
    # toast（约 3s 自动消失）退场后再拍，避免消息弹层残留在截图角落


# ---------- admin：异步任务 ----------
def act_tasks(d):
    softnav(d, '/rbac/tasks')
    crud_query(d, '.tasks-page')
    wait_css_all(d, '.tasks-page .crud-table tbody tr', 25)
    time.sleep(0.8)


# ---------- admin：深色仪表盘 ----------
def act_dark_dashboard(d):
    softnav(d, '/dashboard')
    wait_css(d, '.dashboard-page .stat-card', 25)
    wait_css(d, '.chart-trend canvas', 25)
    d.find_element(By.CSS_SELECTOR, '.theme-toggle').click()
    time.sleep(1.5)
    cls = d.find_element(By.TAG_NAME, 'html').get_attribute('class') or ''
    assert 'dark' in cls, '主题切换失败：html class=%r' % cls


# ---------- admin：Swagger UI（CDP bearer，整页加载） ----------
def act_swagger(d):
    token = api_token('admin', 'Admin@123')
    cdp_bearer(d, token)
    d.get(B8080 + '/swagger-ui.html')
    WebDriverWait(d, 40).until(lambda x: 'Swagger' in (x.title or ''))
    wait_css(d, '.swagger-ui', 40)
    time.sleep(2.5)                        # 等接口列表渲染完


# ---------- admin：Actuator health（CDP bearer，整页加载） ----------
def act_actuator(d):
    token = api_token('admin', 'Admin@123')
    cdp_bearer(d, token)
    d.get(B8080 + '/actuator/health')
    WebDriverWait(d, 20).until(
        lambda x: 'status' in x.find_element(By.TAG_NAME, 'body').text)
    time.sleep(1.0)


# ---------- t001：教学班列表（只读名册视角） ----------
def act_classes_teacher(d):
    softnav(d, '/biz/classes')
    crud_query(d, '.classes-page')
    wait_css_all(d, '.classes-page .crud-table tbody tr', 25)
    time.sleep(0.8)
    has_create = bool(d.find_elements(By.XPATH, '//button[contains(normalize-space(.), "新增教学班")]'))
    print('[check] t001 教学班页「新增教学班」按钮存在？ %s（False 即只读名册视角）' % has_create)


# ---------- t001：成绩中心（其任教班，已发布只读；对照镜） ----------
def act_score_center_teacher(d):
    softnav(d, '/score/center')
    wait_css_all(d, '.score-center-page .score-table tbody tr', 30)
    time.sleep(1.0)
    label = class_label(d)
    print('[check] t001 成绩中心默认班次：%s' % label)


# ---------- t001：统计分析 ----------
def act_stats(d):
    # 重拍轮更新（缺陷 3 已修复）：renderBarChart 现由 loadStats 在拿到 bins 后调用，
    # 分数段直方图（ECharts bar）正常渲染；此处等待 .chart-bar 容器内 canvas 生成。
    # 原逻辑（备份注释）：源码 renderBarChart 定义了但从未调用，构建产物被 tree-shaking
    # 消除，直方图区域实际为空白，故只等卡片与雷达画布。
    softnav(d, '/stats/analysis?classId=1')
    wait_css(d, '.stats-analysis-page .stat-card', 30)
    wait_css(d, '.chart-bar canvas', 40)      # 直方图画布就绪（bins 2/3/4/4/2）
    wait_css(d, '.chart-radar canvas', 40)
    time.sleep(1.5)


# ---------- t001：雷达特写 ----------
def act_radar(d):
    softnav(d, '/stats/analysis?classId=1')
    wait_css(d, '.chart-radar canvas', 40)
    time.sleep(1.5)
    card = d.find_element(By.CSS_SELECTOR, '.radar-card')
    d.execute_script('arguments[0].scrollIntoView({block:"center"})', card)
    time.sleep(1.0)


# ---------- t001：大屏 ----------
def act_bigscreen(d):
    softnav(d, '/stats/bigscreen')
    wait_css(d, '.bigscreen-page .screen-grid', 30)
    wait_css(d, '.chart-avg canvas', 30)
    wait_css(d, '.top10-table tbody tr', 30)
    time.sleep(1.5)


# ---------- t001：预警中心 ----------
def act_warnings(d):
    softnav(d, '/stats/warnings')
    crud_query(d, '.warnings-page')
    wait_css_all(d, '.warnings-page .crud-table tbody tr', 25)
    time.sleep(0.8)


# ---------- s001：学生仪表盘 ----------
def act_student_dashboard(d):
    wait_css(d, '.dashboard-page .stat-card', 25)
    wait_css(d, '.chart-trend canvas', 25)
    time.sleep(1.5)


# ---------- s001：我的成绩 ----------
def act_mine_scores(d):
    softnav(d, '/mine/scores')
    wait_css_all(d, '.mine-scores-page tbody tr', 25)
    time.sleep(1.5)   # 雷达异步渲染


# ---------- s001：GPA 排名 ----------
def act_gpa(d):
    softnav(d, '/rank/gpa')
    wait_css(d, '.rank-gpa-page .el-statistic__number', 25)
    time.sleep(1.0)


# ---------- s001：我要选课 ----------
def act_select_cards(d):
    softnav(d, '/mine/select')
    wait_css_all(d, '.selects-page .class-card', 25)
    time.sleep(1.0)


# ---------- s001：通知中心 ----------
def act_notify(d):
    softnav(d, '/notify/center')
    wait_css_all(d, '.notify-center-page tbody tr', 25)
    time.sleep(0.8)


# ---------- s001：个人中心 ----------
def act_profile(d):
    softnav(d, '/profile')
    wait_css(d, '.profile-page .el-form input', 25)
    time.sleep(0.8)


# ================================================================ 主流程


def phase_login_page():
    """Phase A：8081 登录页（验证码开启）。"""
    d1 = new_driver()
    try:
        capture(d1, 's01_login.png', lambda: act_login_page(d1), settle=1.0)

        def _captcha(d=d1):
            act_captcha_img(d)
            img = d.find_element(By.CSS_SELECTOR, 'img.captcha-img')
            path = os.path.join(OUT, 's01b_captcha.png')
            img.screenshot(path)

        capture(d1, 's01b_captcha.png', _captcha, element=True)
    finally:
        d1.quit()


def phase_admin():
    """Phase B：admin（8080）。全部 fit=True 全页截图（重拍轮）。"""
    d2 = new_driver()
    try:
        login(d2, 'admin', 'Admin@123')
        capture(d2, 's03_dashboard.png', lambda: act_dashboard(d2), settle=2.5, fit=True)
        capture(d2, 's04_users.png', lambda: act_users(d2), fit=True)
        capture(d2, 's05_roles.png', lambda: act_roles_perm_dialog(d2), settle=1.5, fit=True)
        capture(d2, 's06_permissions.png', lambda: act_permissions(d2), fit=True)
        capture(d2, 's07_audits.png', lambda: act_audits_today(d2), fit=True)
        # CL240203（classId=6）草稿录入/编辑/导入：该班任教教师李芳无登录账号，改由 admin 操作
        capture(d2, 's13_score_center.png', lambda: act_score_center_class6(d2), settle=1.5, fit=True)
        capture(d2, 's14_score_editing.png', lambda: act_score_edit(d2), settle=1.5, fit=True)
        capture(d2, 's19_import_progress.png', lambda: act_import_progress(d2), settle=1.5, fit=True)
        capture(d2, 's08_tasks.png', lambda: act_tasks(d2), fit=True)   # 导入后任务列表有真实任务行
        capture(d2, 's11_dark_dashboard.png', lambda: act_dark_dashboard(d2), settle=2.0, fit=True)
        capture(d2, 's09_swagger.png', lambda: act_swagger(d2), settle=2.0, fit=True)
        capture(d2, 's10_actuator.png', lambda: act_actuator(d2), settle=1.0, fit=True)
    finally:
        d2.quit()


def phase_teacher():
    """Phase C：t001（8080）。大屏为 100vh 视口页不 fit（fit 只对文档流/MainLayout 页）。"""
    d3 = new_driver()
    try:
        login(d3, 't001', 'Teacher@123')
        capture(d3, 's12_classes.png', lambda: act_classes_teacher(d3), fit=True)
        capture(d3, 's13t_score_center_t001.png', lambda: act_score_center_teacher(d3), settle=1.5, fit=True)
        capture(d3, 's15_stats.png', lambda: act_stats(d3), settle=2.5, fit=True)

        def _radar(d=d3):
            act_radar(d)
            card = d.find_element(By.CSS_SELECTOR, '.radar-card')
            path = os.path.join(OUT, 's16_radar.png')
            card.screenshot(path)

        capture(d3, 's16_radar.png', _radar, element=True)
        capture(d3, 's17_bigscreen.png', lambda: act_bigscreen(d3), settle=2.5)
        capture(d3, 's18_warnings.png', lambda: act_warnings(d3), fit=True)
    finally:
        d3.quit()


def phase_student():
    """Phase D：s001（8080）。全部 fit=True 全页截图；旧版 s20 手工加高 1080 的做法由 fit_full 取代。"""
    d4 = new_driver()
    try:
        login(d4, 's001', 'Student@123')
        capture(d4, 's20_student_dashboard.png', lambda: act_student_dashboard(d4), settle=2.0, fit=True)
        capture(d4, 's21_mine_scores.png', lambda: act_mine_scores(d4), fit=True)
        capture(d4, 's22_rank_gpa.png', lambda: act_gpa(d4), fit=True)
        capture(d4, 's23_select_cards.png', lambda: act_select_cards(d4), fit=True)
        capture(d4, 's24_notify_center.png', lambda: act_notify(d4), fit=True)
        capture(d4, 's25_profile.png', lambda: act_profile(d4), fit=True)
    finally:
        d4.quit()


def main(argv=None):
    argv = argv if argv is not None else sys.argv[1:]
    phase = (argv[0] if argv else 'all').lower()
    print('=' * 72)
    print('实验四报告截图开始  阶段=%s  输出目录：%s' % (phase, OUT))
    print('=' * 72)
    phases = {
        'login': [phase_login_page],
        'admin': [phase_admin],
        'teacher': [phase_teacher],
        'student': [phase_student],
        'all': [phase_login_page, phase_admin, phase_teacher, phase_student],
    }
    if phase not in phases:
        print('未知阶段: %s（可选 login/admin/teacher/student/all）' % phase)
        return 2
    for fn in phases[phase]:
        fn()

    # ---------- 汇总 ----------
    print('=' * 72)
    print('截图汇总（共 %d 项，失败 %d 项）' % (len(RESULTS), len(FAILURES)))
    print('=' * 72)
    for name, ok, size, note in RESULTS:
        flag = 'OK  ' if ok else 'FAIL'
        print('%s %-30s %9.1f KB %s' % (flag, name, size / 1024.0, note))
    if FAILURES:
        print('-' * 72)
        print('失败清单：')
        for name, reason in FAILURES:
            print('  %s -> %s' % (name, reason))
    print('DONE')
    return 0 if not FAILURES else 1


if __name__ == '__main__':
    try:
        sys.exit(main())
    except Exception:
        traceback.print_exc()
        sys.exit(2)
