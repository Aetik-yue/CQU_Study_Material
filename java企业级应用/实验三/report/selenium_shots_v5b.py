# -*- coding: utf-8 -*-
"""补截：第二班雷达 + 通知 + 个人中心（ESC 关 Modal）。"""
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
        time.sleep(0.8)
        d.find_element(By.NAME, "username").send_keys("s001")
        d.find_element(By.NAME, "password").send_keys("Student@123")
        cap = os.path.join(BASE, "_captcha.png")
        d.find_element(By.XPATH, "//img[contains(@src,'captcha')]").screenshot(cap)
        import ddddocr
        with open(cap, "rb") as f:
            code = ddddocr.DdddOcr(show_ad=False).classification(f.read()).strip()
        print("captcha:", code)
        d.find_element(By.NAME, "captcha").send_keys(code)
        d.find_element(By.CSS_SELECTOR, "button[type='submit']").click()
        time.sleep(1.8)

        d.get(URL + "/my/scores")
        time.sleep(1.0)
        btns = d.find_elements(By.XPATH, "//button[contains(text(),'综合画像')]")
        if len(btns) > 1:
            btns[1].click(); time.sleep(2.2)
            d.save_screenshot(os.path.join(OUT, "s22_radar_s001_cls2.png"))
            print("saved: s22_radar_s001_cls2.png")
            from selenium.webdriver.common.keys import Keys
            d.find_element(By.CSS_SELECTOR, "body").send_keys(Keys.ESCAPE)
            time.sleep(1.0)

        d.get(URL + "/notifications"); time.sleep(0.8)
        d.save_screenshot(os.path.join(OUT, "s18_notifications_s001.png"))
        print("saved: s18_notifications_s001.png")
        d.get(URL + "/profile"); time.sleep(0.8)
        d.save_screenshot(os.path.join(OUT, "s23_profile_s001.png"))
        print("saved: s23_profile_s001.png")
    finally:
        d.quit()
    print("REMAINING DONE")


if __name__ == "__main__":
    main()
