# -*- coding: utf-8 -*-
"""实验五系统截图脚本（重构后的界面）：Selenium + Edge Headless。"""
import os
import sys
import time
import json
import urllib.request
import urllib.error
from selenium import webdriver
from selenium.webdriver.edge.options import Options
from selenium.webdriver.common.by import By
from selenium.webdriver.support.ui import WebDriverWait
from selenium.webdriver.support import expected_conditions as EC

sys.stdout.reconfigure(encoding='utf-8', errors='replace')

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
SCREENS_DIR = os.path.join(BASE_DIR, 'figs', 'screens')
os.makedirs(SCREENS_DIR, exist_ok=True)
URL = os.environ.get('UI_URL', 'http://localhost:5175/')


def verify_security_apis():
    print("=== 安全接口验证 ===")
    req1 = urllib.request.Request('http://localhost:8085/api/crawler/run', method='POST', data=b'')
    try:
        urllib.request.urlopen(req1, timeout=5)
        print("[WARN] 未拦截无 Token 请求")
    except urllib.error.HTTPError as e:
        print(f"[OK] 无 Token 返回 HTTP {e.code}")
    req2 = urllib.request.Request(
        'http://localhost:8085/api/crawler/sources', method='POST',
        headers={'Content-Type': 'application/json', 'X-Admin-Token': 'CQU-NewsPulse-2026'},
        data=json.dumps({'sourceCode': 'evil', 'sourceName': 'x', 'categoryName': 'x',
                         'listUrl': 'http://127.0.0.1:8080/internal', 'parserType': 'CQU_NEWS_V2'}).encode('utf-8'))
    try:
        urllib.request.urlopen(req2, timeout=5)
        print("[WARN] 未拦截 SSRF")
    except urllib.error.HTTPError as e:
        print(f"[OK] SSRF 被拦截 HTTP {e.code}")


def shot(driver, name, full=False):
    path = os.path.join(SCREENS_DIR, name)
    if full:
        h = driver.execute_script("return Math.max(document.body.scrollHeight, document.documentElement.scrollHeight)")
        driver.set_window_size(1366, min(h + 20, 3000))
        time.sleep(0.8)
    driver.save_screenshot(path)
    if full:
        driver.set_window_size(1366, 860)
    print('[SAVED]', path)


def capture_ui():
    opts = Options()
    opts.add_argument('--headless=new')
    opts.add_argument('--window-size=1366,860')
    opts.add_argument('--disable-gpu')
    driver = webdriver.Edge(options=opts)
    wait = WebDriverWait(driver, 20)
    try:
        driver.get(URL)
        wait.until(EC.presence_of_element_located((By.CSS_SELECTOR, '.row')))
        time.sleep(2.0)
        shot(driver, '01-portal-home.png')
        shot(driver, '01b-portal-full.png', full=True)

        driver.execute_script("window.scrollTo(0,0)")
        driver.find_elements(By.CSS_SELECTOR, '.row')[1].click()
        wait.until(EC.presence_of_element_located((By.CSS_SELECTOR, '.reader .title')))
        time.sleep(1.2)
        driver.find_element(By.XPATH, "//footer[contains(@class,'foot')]//button[contains(.,'点赞')]").click()
        time.sleep(0.3)
        driver.find_element(By.XPATH, "//footer[contains(@class,'foot')]//button[contains(.,'收藏')]").click()
        time.sleep(0.8)
        shot(driver, '02-article-reader.png')
        driver.find_element(By.CSS_SELECTOR, '.reader .close').click()
        time.sleep(0.8)

        driver.find_element(By.XPATH, "//nav[contains(@class,'tabs')]//button[contains(.,'数据分析')]").click()
        wait.until(EC.presence_of_element_located((By.CSS_SELECTOR, '.figs')))
        time.sleep(2.2)
        shot(driver, '03-analytics.png', full=True)

        driver.find_element(By.XPATH, "//nav[contains(@class,'tabs')]//button[contains(.,'爬虫控制台')]").click()
        wait.until(EC.presence_of_element_located((By.CSS_SELECTOR, '.bar')))
        time.sleep(1.5)
        shot(driver, '04-crawler-console.png', full=True)
    finally:
        driver.quit()


if __name__ == '__main__':
    verify_security_apis()
    capture_ui()
