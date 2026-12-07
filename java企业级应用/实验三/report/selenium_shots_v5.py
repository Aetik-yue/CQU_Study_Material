# -*- coding: utf-8 -*-
"""全套报告截图 v5：侧栏 v4 + 六维雷达 + 全功能页面（三角色）。
另外把报告需要的「六维雷达」「选课大厅」「侧栏细节」高清截全。"""
import io
import os
import sys
import time

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")

from selenium import webdriver
from selenium.webdriver.common.by import By
from selenium.webdriver.edge.options import Options
from selenium.webdriver.support.ui import WebDriverWait
from selenium.webdriver.support import expected_conditions as EC

BASE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(BASE, "figs", "screens")
URL = "http://localhost:8080/webgrade"


def make():
    o = Options()
    o.add_argument("--start-maximized")
    o.add_argument("--log-level=3")
    o.add_experimental_option("excludeSwitches", ["enable-logging"])
    d = webdriver.Edge(options=o)
    d.set_window_size(1366, 850)
    return d


def shot(d, name):
    d.save_screenshot(os.path.join(OUT, name))
    print("saved:", name)


def login(d, u, p, tries=3):
    """登录（验证码 OCR 识别失败自动刷新重试，最多 tries 次）"""
    import ddddocr
    for attempt in range(1, tries + 1):
        d.get(URL + "/login")
        WebDriverWait(d, 12).until(EC.presence_of_element_located((By.CSS_SELECTOR, "body")))
        time.sleep(0.8)
        d.find_element(By.NAME, "username").send_keys(u)
        d.find_element(By.NAME, "password").send_keys(p)
        cap = os.path.join(BASE, "_captcha.png")
        d.find_element(By.XPATH, "//img[contains(@src,'captcha')]").screenshot(cap)
        with open(cap, "rb") as f:
            code = ddddocr.DdddOcr(show_ad=False).classification(f.read()).strip()
        print("captcha:", code)
        d.find_element(By.NAME, "captcha").send_keys(code)
        d.find_element(By.CSS_SELECTOR, "button[type='submit']").click()
        time.sleep(1.8)
        if "/dashboard" in d.current_url:
            print("login ok:", u)
            return
        print("login retry %d/%d, at: %s" % (attempt, tries, d.current_url))
    raise AssertionError("login failed: " + d.current_url)


def go(d, path, wait=1.0):
    d.get(URL + path)
    time.sleep(wait)


def main():
    d = make()
    try:
        # ---- 登录页（光斑+玻璃卡） ----
        d.get(URL + "/login")
        time.sleep(1.2)
        shot(d, "s00_login.png")

        # ---- ADMIN ----
        login(d, "admin", "Admin@123")
        time.sleep(1.2)
        shot(d, "s01_dashboard_admin.png")
        go(d, "/students"); shot(d, "s02_students_admin.png")
        go(d, "/classes?act=detail&id=1", 1.2); shot(d, "s03_class_detail.png")
        go(d, "/admin/users"); shot(d, "s04_user_admin.png")
        go(d, "/admin/roles", 1.2); shot(d, "s05_role_admin.png")
        go(d, "/admin/permissions", 1.0); shot(d, "s20_perm_admin.png")
        go(d, "/admin/audit"); shot(d, "s06_audit_admin.png")
        go(d, "/admin/tasks"); shot(d, "s21_task_admin.png")
        go(d, "/admin/metrics", 1.6); shot(d, "s07_metrics_admin.png")
        go(d, "/stats", 2.0); shot(d, "s08_stats.png")
        go(d, "/stats?act=bigscreen", 1.8); shot(d, "s09_bigscreen.png")
        go(d, "/warnings", 1.0); shot(d, "s19_warnings.png")

        # 登出 → TEACHER
        go(d, "/login?act=logout", 1.2)
        try: d.switch_to.alert.accept()
        except Exception: pass
        time.sleep(0.8)
        login(d, "t001", "Teacher@123")
        shot(d, "s10_menu_teacher.png")
        # s11：教师端成绩录入入口（班级卡片列表），等卡片文本出现确保渲染完成
        go(d, "/scores", 1.0)
        try:
            WebDriverWait(d, 8).until(EC.text_to_be_present_in_element((By.TAG_NAME, "body"), "录入进度"))
        except Exception: pass
        time.sleep(0.4)
        shot(d, "s11_score_list_t001.png")
        go(d, "/scores?act=edit&classId=1", 1.2); shot(d, "s12_score_edit_t001.png")
        # s13：真实点击「导入」进入批量导入页，等待上传卡片文本出现（评审：此前截成与 s11 相同的入口页）
        go(d, "/scores", 1.0)
        try:
            imp = d.find_element(By.XPATH, "//a[contains(@href,'scores/import')]")
            imp.click()
        except Exception:
            d.get(URL + "/scores/import?classId=1")
        try:
            WebDriverWait(d, 8).until(EC.text_to_be_present_in_element((By.TAG_NAME, "body"), "上传 CSV 文件"))
        except Exception: pass
        time.sleep(0.6)
        shot(d, "s13_import_t001.png")

        # 登出 → STUDENT
        go(d, "/login?act=logout", 1.2)
        try: d.switch_to.alert.accept()
        except Exception: pass
        time.sleep(0.8)
        login(d, "s001", "Student@123")
        shot(d, "s14_menu_student.png")
        go(d, "/selects", 1.0); shot(d, "s15_select_s001.png")
        go(d, "/my/scores", 1.0); shot(d, "s16_myscore_s001.png")

        # 六维综合素质画像（两个班各一张）
        btns = d.find_elements(By.XPATH, "//button[contains(text(),'综合画像')]")
        if btns:
            btns[0].click(); time.sleep(2.2)
            shot(d, "s17_radar_s001.png")
            d.find_element(By.CSS_SELECTOR, "#radarModal .btn-close").click(); time.sleep(0.8)
            if len(btns) > 1:
                btns[1].click(); time.sleep(2.2)
                shot(d, "s22_radar_s001_cls2.png")
                d.find_element(By.CSS_SELECTOR, "#radarModal .btn-close").click(); time.sleep(0.6)

        go(d, "/notifications"); shot(d, "s18_notifications_s001.png")
        go(d, "/profile", 0.8); shot(d, "s23_profile_s001.png")
    finally:
        d.quit()
    print("ALL SHOTS DONE")


if __name__ == "__main__":
    main()
