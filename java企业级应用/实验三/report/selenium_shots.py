# -*- coding: utf-8 -*-
"""Selenium(Edge) 三角色真实截图：登录（读验证码截图→人工/AI 识别→填入）→ 逐页保存。
验证码识别：截验证码区域后用 PaddleOCR 不可用则退化为“截图输出+人眼/多轮重试”。
本脚本采用：验证码图保存 → 调用 ddddocr（若装）→ 否则保存后人工输入。
为自动化，优先 ddddocr；未安装则打印验证码图路径并等待 input（交互模式）。
"""
import io
import os
import sys
import time

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")

from selenium import webdriver
from selenium.webdriver.common.by import By
from selenium.webdriver.edge.options import Options
from selenium.webdriver.edge.service import Service
from selenium.webdriver.support.ui import WebDriverWait
from selenium.webdriver.support import expected_conditions as EC

BASE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(BASE, "figs", "screens")
URL = "http://localhost:8080/webgrade"

def make_driver():
    o = Options()
    o.add_argument("--start-maximized")
    o.add_argument("--disable-gpu")
    o.add_argument("--log-level=3")
    o.add_experimental_option("excludeSwitches", ["enable-logging"])
    try:
        # Selenium 4.6+ 自带 driver 管理（Selenium Manager 自动下载 msedgedriver）
        return webdriver.Edge(options=o)
    except Exception as e:
        print("edge fail, try chrome:", e)
        return webdriver.Chrome(options=Options())

def shot(d, name):
    d.save_screenshot(os.path.join(OUT, name))
    print("saved:", name)

def wait_ready(d, timeout=12):
    WebDriverWait(d, timeout).until(
        EC.presence_of_element_located((By.CSS_SELECTOR, "body")))

def login(d, username, password):
    d.get(URL + "/login")
    wait_ready(d)
    time.sleep(0.6)
    d.find_element(By.NAME, "username").clear()
    d.find_element(By.NAME, "username").send_keys(username)
    d.find_element(By.NAME, "password").clear()
    d.find_element(By.NAME, "password").send_keys(password)

    # 验证码：截 captcha 图元素 → 识别
    captcha_path = os.path.join(BASE, "_captcha.png")
    d.find_element(By.XPATH, "//img[contains(@src,'captcha')]").screenshot(captcha_path)
    code = recognize(captcha_path)
    print(f"[{username}] captcha -> {code}")
    d.find_element(By.NAME, "captcha").clear()
    d.find_element(By.NAME, "captcha").send_keys(code)
    d.find_element(By.CSS_SELECTOR, "button[type='submit']").click()
    time.sleep(1.6)
    if "/dashboard" not in d.current_url:
        raise RuntimeError(f"login failed, url={d.current_url}")
    print("login ok:", username)

def recognize(img_path):
    try:
        import ddddocr
        with open(img_path, "rb") as f:
            return ddddocr.DdddOcr(show_ad=False).classification(f.read()).strip()
    except Exception as e:
        print("ddddocr 不可用（pip install ddddocr 可启用自动识别）:", e)
        raise SystemExit("请先: pip install ddddocr")

def main():
    os.makedirs(OUT, exist_ok=True)
    d = make_driver()
    d.set_window_size(1366, 850)
    try:
        # ---------- ADMIN ----------
        login(d, "admin", "Admin@123")
        pages_admin = [
            ("/classes?act=detail&id=1", "s03_class_detail.png", 1.2),
            ("/admin/users", "s04_user_admin.png", 0.8),
            ("/admin/roles", "s05_role_admin.png", 1.2),
            ("/admin/audit", "s06_audit_admin.png", 0.8),
            ("/admin/metrics", "s07_metrics_admin.png", 1.5),
            ("/warnings", "s19_warnings.png", 1.0),
            ("/scores?act=edit&classId=1", "s12_score_edit.png", 1.0),
            ("/scores?act=import&classId=1", "s13_import.png", 1.0),
        ]
        for path, name, wait in pages_admin:
            d.get(URL + path)
            wait_ready(d)
            time.sleep(wait)
            shot(d, name)

        # ---------- TEACHER ----------
        d.get(URL + "/login?act=logout")
        time.sleep(1.2)
        try:
            d.switch_to.alert.accept()
        except Exception:
            pass
        login(d, "t001", "Teacher@123")
        pages_teacher = [
            ("/dashboard", "s10_menu_teacher.png", 0.8),
            ("/scores", "s11_score_list_t001.png", 1.0),
        ]
        for path, name, wait in pages_teacher:
            d.get(URL + path)
            wait_ready(d)
            time.sleep(wait)
            shot(d, name)

        # ---------- STUDENT ----------
        d.get(URL + "/login?act=logout")
        time.sleep(1.2)
        try:
            d.switch_to.alert.accept()
        except Exception:
            pass
        login(d, "s001", "Student@123")
        pages_student = [
            ("/dashboard", "s14_menu_student.png", 0.8),
            ("/selects", "s15_select_s001.png", 1.0),
            ("/my/scores", "s16_myscore_s001.png", 1.0),
            ("/notifications", "s18_notifications_s001.png", 0.8),
        ]
        for path, name, wait in pages_student:
            d.get(URL + path)
            wait_ready(d)
            time.sleep(wait)
            shot(d, name)

        # 雷达图弹窗
        d.get(URL + "/my/scores")
        wait_ready(d)
        time.sleep(0.8)
        btns = d.find_elements(By.XPATH, "//button[contains(text(),'雷达图')]")
        if btns:
            btns[0].click()
            time.sleep(2.0)
            shot(d, "s17_radar_s001.png")
    finally:
        d.quit()
    print("ALL DONE")

if __name__ == "__main__":
    main()
