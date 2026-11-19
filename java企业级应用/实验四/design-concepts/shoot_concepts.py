# -*- coding: utf-8 -*-
"""概念图截图：concept-a/b/c/d.html -> concept-a/b/c/d.png（1440 宽全页）。"""
import io
import os
import sys
import time

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8', errors='replace')

from selenium import webdriver
from selenium.webdriver.edge.options import Options as EdgeOptions
from selenium.webdriver.edge.service import Service as EdgeService

BASE = os.path.dirname(os.path.abspath(__file__))
CONCEPTS = ['concept-a', 'concept-b', 'concept-c', 'concept-d']

cache = os.path.join(os.path.expanduser('~'), '.cache', 'selenium', 'msedgedriver', 'win64')
exe = None
if os.path.isdir(cache):
    for name in sorted(os.listdir(cache), reverse=True):
        cand = os.path.join(cache, name, 'msedgedriver.exe')
        if os.path.exists(cand):
            exe = cand
            break

opts = EdgeOptions()
opts.add_experimental_option('excludeSwitches', ['enable-logging'])
opts.add_argument('--window-size=1440,900')
drv = webdriver.Edge(service=EdgeService(executable_path=exe) if exe else EdgeService(), options=opts)
try:
    for name in CONCEPTS:
        path = os.path.join(BASE, name + '.html')
        drv.get('file:///' + path.replace('\\', '/'))
        time.sleep(2.4)  # 等网络字体加载
        # 字体加载完成后二次测量，并强制回顶（避免滚动偏移混入截图）
        drv.execute_script('window.scrollTo(0,0);')
        h = drv.execute_script('return Math.max(document.body.scrollHeight, document.documentElement.scrollHeight)')
        h = min(int(h) + 60, 2600)
        drv.execute_cdp_cmd('Emulation.setDeviceMetricsOverride',
                            {'width': 1440, 'height': h, 'deviceScaleFactor': 1, 'mobile': False})
        time.sleep(0.7)
        drv.execute_script('window.scrollTo(0,0);')
        out = os.path.join(BASE, name + '.png')
        drv.save_screenshot(out)
        drv.execute_cdp_cmd('Emulation.clearDeviceMetricsOverride', {})
        print('[OK] %s.png  h=%d  %.1f KB' % (name, h, os.path.getsize(out) / 1024))
finally:
    drv.quit()
print('DONE')
