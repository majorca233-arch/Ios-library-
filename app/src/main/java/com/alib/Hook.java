package com.alib;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import de.robv.android.xposed.*;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.lang.ref.WeakReference;

public class Hook implements IXposedHookLoadPackage {
    private static final String TAG = "alib_view";
    private static WeakReference<Activity> current = new WeakReference<>(null);

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam p) {
        android.util.Log.e("AppLibrary", "load " + p.packageName);
        XposedBridge.log("AppLibrary: load " + p.packageName);
        if (!p.packageName.equals("com.sec.android.app.launcher")) return;
        XposedBridge.log("AppLibrary: loaded into launcher");

        XposedHelpers.findAndHookMethod(Activity.class, "onResume", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam m) {
                current = new WeakReference<>((Activity) m.thisObject);
            }
        });
        // кнопка «Домой» и уход с рабочего стола закрывают библиотеку
        XC_MethodHook close = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam m) {
                close((Activity) m.thisObject);
            }
        };
        XposedHelpers.findAndHookMethod(Activity.class, "onStop", close);
        XposedHelpers.findAndHookMethod(Activity.class, "onNewIntent", Intent.class, close);

        XposedBridge.hookAllMethods(Instrumentation.class, "execStartActivity", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam m) {
                Intent intent = null;
                for (Object o : m.args) if (o instanceof Intent) intent = (Intent) o;
                if (intent == null) return;
                String s = intent.toUri(0);
                XposedBridge.log("AppLibrary: start " + s);
                Activity a = current.get();
                if (a == null || !s.contains("galaxyfinder")) return;
                a.runOnUiThread(() -> open(a));
                m.setResult(null);
            }
        });
    }

    private static void open(Activity a) {
        try {
            ViewGroup root = a.findViewById(android.R.id.content);
            if (root.findViewWithTag(TAG) != null) return;
            View v = new LibraryView(a);
            v.setTag(TAG);
            v.setElevation(1000f);
            root.addView(v, new ViewGroup.LayoutParams(-1, -1));
            v.requestApplyInsets();
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    static void close(Activity a) {
        ViewGroup root = a.findViewById(android.R.id.content);
        if (root == null) return;
        View v = root.findViewWithTag(TAG);
        if (v != null) root.removeView(v);
    }
}
