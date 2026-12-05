package com.smartx.cinema.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast

private const val CHROME_PACKAGE = "com.android.chrome"

internal object ExternalBrowserLauncher {

  fun isChromeInstalled(context: Context): Boolean {
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(
          CHROME_PACKAGE,
          PackageManager.PackageInfoFlags.of(0L),
        )
      } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(CHROME_PACKAGE, 0)
      }
      true
    } catch (_: Exception) {
      false
    }
  }

  fun openInChrome(context: Context, rawUrl: String) {
    val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return
    val chromeIntent =
      Intent(Intent.ACTION_VIEW, uri).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
        setPackage(CHROME_PACKAGE)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    val canHandleChrome =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.resolveActivity(
          chromeIntent,
          PackageManager.ResolveInfoFlags.of(0L),
        ) != null
      } else {
        @Suppress("DEPRECATION")
        context.packageManager.resolveActivity(chromeIntent, 0) != null
      }

    if (canHandleChrome) {
      runCatching { context.startActivity(chromeIntent) }
    } else {
      Toast.makeText(
          context,
          "Google Chrome is not installed; choose an available browser.",
          Toast.LENGTH_SHORT,
        )
        .show()
      openInAnotherBrowser(context, rawUrl)
    }
  }

  fun openInAnotherBrowser(context: Context, rawUrl: String) {
    val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return
    val baseIntent =
      Intent(Intent.ACTION_VIEW, uri).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
      }
    val resolved =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.queryIntentActivities(
          baseIntent,
          PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
        )
      } else {
        @Suppress("DEPRECATION")
        context.packageManager.queryIntentActivities(baseIntent, PackageManager.MATCH_DEFAULT_ONLY)
      }

    val alternativeIntents =
      resolved
        .map { it.activityInfo.packageName }
        .distinct()
        .filter { pkg -> pkg != context.packageName && pkg != CHROME_PACKAGE }
        .map { pkg ->
          Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          }
        }

    if (alternativeIntents.isNotEmpty()) {
      val primary = alternativeIntents.first()
      val chooser =
        Intent.createChooser(primary, "Open Facebook video in browser").apply {
          if (alternativeIntents.size > 1) {
            putExtra(
              Intent.EXTRA_INITIAL_INTENTS,
              alternativeIntents.drop(1).toTypedArray(),
            )
          }
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      runCatching { context.startActivity(chooser) }
    } else {
      val fallbackChooser =
        Intent.createChooser(
            baseIntent.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) },
            "Open Facebook video in browser",
          )
          .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
      val launched = runCatching { context.startActivity(fallbackChooser) }.isSuccess
      if (!launched) {
        Toast.makeText(context, "No external browser found on this device.", Toast.LENGTH_SHORT)
          .show()
      }
    }
  }
}
