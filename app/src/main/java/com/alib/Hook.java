package com.alib;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import de.robv.android.xposed.*;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class Hook implements IXposedHookLoadPackage {
    private static final String TAG = "alib_view";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam p) {
        if (!p.packageName.equals("com.samsung.android.app.galaxyfinder")) return;
        XposedHelpers.findAndHookMethod(Activity.class, "onPostCreate", Bundle.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam m) {
                Activity a = (Activity) m.thisObject;
                String n = a.getClass().getName();
                XposedBridge.log("AppLibrary: activity " + n);
                if (n.matches("(?i).*(setting|preference|permission|about).*")) return;
                try {
                    ViewGroup root = a.findViewById(android.R.id.content);
                    if (root.findViewWithTag(TAG) != null) return;
                    View v = new LibraryView(a);
                    v.setTag(TAG);
                    v.setElevation(1000f);
                    root.addView(v, new ViewGroup.LayoutParams(-1, -1));
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
            }
        });
    }
}
