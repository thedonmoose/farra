package com.thedonmoose.farra.restore

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

internal data class SecondaryHomeCandidate(
    val packageName: String,
    val className: String,
    val isSystemApp: Boolean,
)

internal fun selectSecondaryHomeComponent(
    defaultHomePackage: String?,
    candidates: List<SecondaryHomeCandidate>,
): SecondaryHomeCandidate? {
    if (defaultHomePackage != null && defaultHomePackage != ANDROID_PACKAGE) {
        candidates.firstOrNull { it.packageName == defaultHomePackage }?.let { return it }
    }
    return candidates.firstOrNull { it.isSystemApp } ?: candidates.firstOrNull()
}

internal fun resolveSecondaryHomeIntent(context: Context): Intent? {
    val packageManager = context.packageManager
    val defaultHomePackage = packageManager.resolveActivity(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
        PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
    )?.activityInfo?.packageName
    val candidates = packageManager.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_SECONDARY_HOME),
        PackageManager.ResolveInfoFlags.of(0),
    ).mapNotNull { info ->
        val activity = info.activityInfo ?: return@mapNotNull null
        SecondaryHomeCandidate(
            packageName = activity.packageName,
            className = activity.name,
            isSystemApp = activity.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0,
        )
    }
    val chosen = selectSecondaryHomeComponent(defaultHomePackage, candidates) ?: return null
    return Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_SECONDARY_HOME)
        .setClassName(chosen.packageName, chosen.className)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
}

private const val ANDROID_PACKAGE = "android"
