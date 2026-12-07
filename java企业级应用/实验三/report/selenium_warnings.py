# -*- coding: utf-8 -*-
"""单页补截：admin → /warnings（等不及格数据注入后）。"""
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
        d.get(URL + "/login")
        WebDriverWait(d, 12).until(EC.presence_of_element_located((By.CSS_SELECTOR, "body")))
        time.sleep(0.6)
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
        time.sleep(1.8)
        assert "/dashboard" in d.current_url, d.current_url

        d.get(URL + "/warnings")
        time.sleep(1.0)
        d.save_screenshot(os.path.join(OUT, "s19_warnings.png"))
        print("saved: s19_warnings.png")
    finally:
        d.quit()


if __name__ == "__main__":
    main()
