package com.serotonin.imageslider.admin

import android.app.admin.DeviceAdminReceiver

/**
 * 화면을 즉시 끄기 위한 기기 관리자.
 *
 * 앱이 스스로 화면을 끄는 방법은 Android 에 사실상 이것 하나뿐이다.
 * `PowerManager.goToSleep` 은 시스템 앱만 쓸 수 있고, 화면 유지 플래그를 푸는 것으로는
 * 태블릿 자체 화면 꺼짐 시간(기본 30초)을 기다려야 한다.
 *
 * 쓰는 권한은 `force-lock` 하나뿐이다(`res/xml/device_admin.xml`).
 * 화면 잠금 외에 초기화·비밀번호 변경 같은 권한은 요구하지 않는다.
 */
class ScreenLockAdminReceiver : DeviceAdminReceiver()
