package com.msnguard.vpn

import androidx.core.content.FileProvider

/**
 * v2.12 — داخل میانپور: کلاس جدا برای فایل‌پروایدر ماژول تا مرچ منیفست،
 * فایل‌پروایدر خود میانپور (androidx.core.content.FileProvider) را با این
 * یکی قاطی نکند و هر دو با مجوز (authority) مستقل خودشان کار کنند.
 */
class EngineFileProvider : FileProvider()
