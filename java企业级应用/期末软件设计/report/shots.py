#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
GradeCloud 期末软件设计报告真实浏览器自动化截图脚本（shots.py）
"""

import json
import os
import sys
import time

try:
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")
except Exception:
    pass

from selenium import webdriver
from selenium.webdriver.common.by import By
from selenium.webdriver.edge.options import Options as EdgeOptions
from selenium.webdriver.edge.service import Service as EdgeService
from selenium.webdriver.support import expected_conditions as EC
from selenium.webdriver.support.ui import WebDriverWait

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(BASE_DIR, "figs", "screens")
os.makedirs(OUT, exist_ok=True)

GW = "http://localhost:8080"
EUREKA = "http://localhost:8761"


def _edge_driver_path():
    cache = os.path.join(os.path.expanduser("~"), ".cache", "selenium", "msedgedriver", "win64")
    if os.path.isdir(cache):
        best = None
        for name in os.listdir(cache):
            exe = os.path.join(cache, name, "msedgedriver.exe")
            if os.path.exists(exe):
                if best is None or name > best[0]:
                    best = (name, exe)
        if best:
            return best[1]
    return None


def new_driver(width=1366, height=860):
    opts = EdgeOptions()
    opts.add_argument("--headless=new")
    opts.add_argument("--disable-gpu")
    opts.add_experimental_option("excludeSwitches", ["enable-logging"])
    opts.add_argument(f"--window-size={width},{height}")
    opts.add_argument("--lang=zh-CN")
    path = _edge_driver_path()
    drv = webdriver.Edge(service=EdgeService(executable_path=path), options=opts) if path else webdriver.Edge(options=opts)
    drv.set_window_size(width, height)
    return drv


def wait_css(d, css, timeout=20):
    return WebDriverWait(d, timeout).until(EC.visibility_of_element_located((By.CSS_SELECTOR, css)))


def click_text(d, text, timeout=15):
    btn = WebDriverWait(d, timeout).until(
        EC.element_to_be_clickable((By.XPATH, f'//button[contains(normalize-space(.), "{text}")]')))
    btn.click()
    return btn


def softnav(d, path):
    d.execute_script(
        "const a=document.querySelector('#app').__vue_app__;"
        f"a.config.globalProperties.$router.push({json.dumps(path)});"
    )
    time.sleep(1.0)


def fit_full(d, max_h=1750):
    try:
        h = d.execute_script(
            "const m=document.querySelector('.layout-main');"
            "return m ? Math.ceil(m.scrollHeight) : document.documentElement.scrollHeight;"
        )
    except Exception:
        h = 860
    h = min(max(int(h) + 120, 860), max_h)
    d.execute_cdp_cmd("Emulation.setDeviceMetricsOverride",
                      {"width": 1366, "height": h, "deviceScaleFactor": 1, "mobile": False})
    time.sleep(0.7)


def reset_viewport(d, width=1366, height=860):
    d.execute_cdp_cmd("Emulation.setDeviceMetricsOverride",
                      {"width": width, "height": height, "deviceScaleFactor": 1, "mobile": False})
    time.sleep(0.3)


def shot(d, name, settle=1.0):
    time.sleep(settle)
    path = os.path.join(OUT, name)
    d.save_screenshot(path)
    print(f"[SHOT] {name:30s} {os.path.getsize(path) / 1024.0:7.1f} KB")


def login(d, user, pwd, land="/dashboard", land_sel=".dashboard-page .stat-card"):
    reset_viewport(d)
    d.get(GW + "/login")
    wait_css(d, 'input[placeholder="请输入用户名"]', 25)
    d.find_element(By.CSS_SELECTOR, 'input[placeholder="请输入用户名"]').clear()
    d.find_element(By.CSS_SELECTOR, 'input[placeholder="请输入用户名"]').send_keys(user)
    d.find_element(By.CSS_SELECTOR, 'input[placeholder="请输入密码"]').clear()
    d.find_element(By.CSS_SELECTOR, 'input[placeholder="请输入密码"]').send_keys(pwd)
    click_text(d, "登")
    WebDriverWait(d, 20).until(lambda drv: "/login" not in drv.current_url)
    time.sleep(1.2)
    cur = d.execute_script(
        "const a=document.querySelector('#app').__vue_app__;"
        "return a ? a.config.globalProperties.$router.currentRoute.value.path : null"
    )
    if cur != land:
        softnav(d, land)
    wait_css(d, land_sel, 20)
    time.sleep(0.8)


def logout(d):
    d.execute_script("localStorage.clear(); sessionStorage.clear();")


def main():
    d = new_driver()
    try:
        # 1. Eureka 注册中心控制台
        d.get(EUREKA + "/")
        wait_css(d, "#instances", 20)
        shot(d, "01-eureka.png", 1.0)

        # 2. 聚合 Swagger UI
        d.get(GW + "/swagger-ui.html")
        wait_css(d, ".swagger-ui .topbar", 25)
        time.sleep(1.5)
        shot(d, "02-swagger-gateway.png", 1.0)

        # 3. 登录页
        d.get(GW + "/login")
        wait_css(d, ".card", 20)
        shot(d, "03-login.png", 1.0)

        # 4. ADMIN 仪表盘
        login(d, "admin", "Admin@123", "/dashboard", ".dashboard-page .stat-card")
        fit_full(d)
        shot(d, "04-admin-dashboard.png", 1.2)

        # 5. ADMIN 微服务集群治理中心
        reset_viewport(d)
        softnav(d, "/ops/governance")
        wait_css(d, ".governance-page .kpi-card", 20)
        time.sleep(1.2)
        fit_full(d)
        shot(d, "05-ops-governance.png", 1.2)

        # 6. ADMIN Resilience4j 熔断降级演练 (注入 4 次 503 故障)
        reset_viewport(d)
        for _ in range(4):
            click_text(d, "注入 503 故障触发熔断")
            time.sleep(0.7)
        wait_css(d, ".drill-alert", 10)
        fit_full(d)
        shot(d, "06-circuit-drill.png", 1.0)

        # 7. ADMIN 学业预警中心
        reset_viewport(d)
        softnav(d, "/stats/warnings")
        wait_css(d, ".warnings-page", 20)
        time.sleep(1.0)
        fit_full(d)
        shot(d, "07-warnings.png", 1.0)

        # 8. DataV 大屏
        reset_viewport(d)
        softnav(d, "/stats/bigscreen")
        wait_css(d, ".bigscreen-page", 20)
        time.sleep(1.8)
        shot(d, "08-stats-bigscreen.png", 1.0)

        # 9. TEACHER 成绩中心 + AI 学情诊断抽屉
        logout(d)
        login(d, "t001", "Teacher@123", "/score/center", ".score-center-page .score-table")
        fit_full(d)
        shot(d, "09-teacher-score-center.png", 1.0)

        reset_viewport(d)
        click_text(d, "AI 学情诊断与评语")
        wait_css(d, ".ai-class-drawer", 15)
        time.sleep(1.0)
        shot(d, "10-teacher-ai-diagnosis.png", 1.0)

        # 10. STUDENT 我的成绩 + AI 学业诊断抽屉 + GPA 排名
        logout(d)
        login(d, "s001", "Student@123", "/mine/scores", ".mine-scores-page .table-card")
        fit_full(d)
        shot(d, "11-student-my-scores.png", 1.2)

        reset_viewport(d)
        click_text(d, "AI 智能学业诊断")
        wait_css(d, ".ai-drawer-body", 15)
        time.sleep(1.0)
        shot(d, "12-student-ai-diagnosis.png", 1.0)

        reset_viewport(d)
        softnav(d, "/rank/gpa")
        wait_css(d, ".gpa-card", 15)
        time.sleep(1.0)
        fit_full(d)
        shot(d, "13-student-gpa-rank.png", 1.0)

        print("=== ALL SCREENSHOTS CAPTURED ===")
    finally:
        d.quit()


if __name__ == "__main__":
    main()
