package org.kinolite.probe;

import android.os.Build;
import android.view.View;
import android.view.WindowInsets;

/** Preserve original padding and keep controls outside system bars/cutouts on API 35+. */
final class SafeInsets {
    private SafeInsets() {}
    static void apply(View root) {
        if(Build.VERSION.SDK_INT<35) return;
        final int left=root.getPaddingLeft(), top=root.getPaddingTop();
        final int right=root.getPaddingRight(), bottom=root.getPaddingBottom();
        root.setOnApplyWindowInsetsListener((view,insets)->{
            android.graphics.Insets safe=insets.getInsets(
                WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            view.setPadding(left+safe.left,top+safe.top,right+safe.right,bottom+safe.bottom);
            return WindowInsets.CONSUMED;
        });
        root.requestApplyInsets();
    }
}
