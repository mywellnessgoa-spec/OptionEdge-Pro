package com.optionedge.pro;

import android.app.AlertDialog;
import android.content.pm.PackageInfo;

final class AppUpdate {
  static void menu(MainActivity activity) {
    try {
      PackageInfo installed =
          activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
      new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
          .setTitle("App version and updates")
          .setMessage("Installed version " + installed.versionName + "\n\n"
              + "OptionEdge does not install updates itself. Use the same distribution channel for updates "
              + "and keep Google Play Protect enabled.")
          .setPositiveButton("Done", null)
          .show();
    } catch (Exception error) {
      activity.warn(error);
    }
  }
}
