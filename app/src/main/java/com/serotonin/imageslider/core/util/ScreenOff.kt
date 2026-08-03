package com.serotonin.imageslider.core.util

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.serotonin.imageslider.admin.ScreenLockAdminReceiver

/**
 * 휴식이 시작되거나 운영 시간이 끝날 때 화면을 즉시 끈다.
 *
 * 가족이 모두 없는 시간에 태블릿만 혼자 켜져 있으면 의미가 없다는 요구에서 나온 기능이다.
 *
 * 화면 유지 플래그를 푸는 것만으로는 태블릿 자체 화면 꺼짐 시간(기본 30초)을 기다려야 한다.
 * 즉시 끄려면 기기 관리자의 `lockNow()` 가 필요하며, 이는 사용자가 직접 허용해야 한다.
 * 허용하지 않아도 앱은 정상 동작하고, 화면만 30초 뒤에 꺼진다.
 */
object ScreenOff {

    private fun component(context: Context) = ComponentName(context, ScreenLockAdminReceiver::class.java)

    private fun policyManager(context: Context) =
        context.getSystemService(DevicePolicyManager::class.java)

    /** 기기 관리자가 켜져 있어 화면을 즉시 끌 수 있는지. */
    fun available(context: Context): Boolean =
        runCatching { policyManager(context).isAdminActive(component(context)) }.getOrDefault(false)

    /** 사용자가 허용을 누를 화면. 설명 문구도 함께 보여 준다. */
    fun enableIntent(context: Context): Intent =
        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component(context))
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "휴식 시간이 시작되거나 운영 시간이 끝날 때 태블릿 화면을 곧바로 끄기 위해 사용합니다. " +
                    "화면을 끄는 것 외에 다른 일은 하지 않습니다.",
            )

    /** 허용을 해제하는 화면으로 보낸다. */
    fun disable(context: Context) {
        runCatching { policyManager(context).removeActiveAdmin(component(context)) }
    }

    /**
     * 화면을 즉시 끈다. 허용돼 있지 않으면 아무 일도 하지 않는다.
     * 이 경우 화면 유지만 풀려 있으므로 태블릿 설정의 화면 꺼짐 시간이 지나면 꺼진다.
     */
    fun lockNow(context: Context): Boolean {
        if (!available(context)) return false
        return runCatching { policyManager(context).lockNow(); true }.getOrDefault(false)
    }
}
