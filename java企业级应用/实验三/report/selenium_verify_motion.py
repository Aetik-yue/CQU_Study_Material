# -*- coding: utf-8 -*-
"""微交互增强效果验证：截登录页 + admin 工作台 + 学生管理 + 统计页。"""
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


def main():
    o = Options()
    o.add_argument("--start-maximized")
    o.add_argument("--log-level=3")
    o.add_experimental_option("excludeSwitches", ["enable-logging"])
    d = webdriver.Edge(options=o)
    d.set_window_size(1366, 850)
    try:
        # 登录页（光斑 + 玻璃卡片）
        d.get(URL + "/login")
        WebDriverWait(d, 12).until(EC.presence_of_element_located((By.CSS_SELECTOR, "body")))
        time.sleep(1.2)
        d.save_screenshot(os.path.join(OUT, "s00_login.png"))
        print("saved: s00_login.png")

        # 登录
        d.find_element(By.NAME, "username").send_keys("admin")
        d.find_element(By.NAME, "password").send_keys("Admin@123")
        cap_path = os.path.join(BASE, "_captcha.png")
        d.find_element(By.XPATH, "//img[contains(@src,'captcha')]").screenshot(cap_path)
        import ddddocr
        with open(cap_path, "rb") as f:
            code = ddddocr.DdddOcr(show_ad=False).classification(f.read()).strip()
        print("captcha:", code)
        d.find_element(By.NAME, "captcha").send_keys(code)
        d.find_element(By.CSS_SELECTOR, "button[type='submit']").click()
        time.sleep(2.0)
        assert "/dashboard" in d.current_url, d.current_url

        # 工作台（CountUp 进行中→完成后截）
        time.sleep(1.5)
        d.save_screenshot(os.path.join(OUT, "s01_dashboard_admin.png"))
        print("saved: s01_dashboard_admin.png")

        # 学生管理（表格行 hover 效果在静态截图中不可见，但确认样式无回归）
        d.get(URL + "/students")
        time.sleep(1.0)
        d.save_screenshot(os.path.join(OUT, "s02_students_admin.png"))
        print("saved: s02_students_admin.png")

        # 统计页（动态卡片 CountUp 后）
        d.get(URL + "/stats")
        time.sleep(2.0)
        d.save_screenshot(os.path.join(OUT, "s08_stats.png"))
        print("saved: s08_stats.png")
    finally:
        d.quit()
    print("VERIFY DONE")


if __name__ == "__main__":
    main()
