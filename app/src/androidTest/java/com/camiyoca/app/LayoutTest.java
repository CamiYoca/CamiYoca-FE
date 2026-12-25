package com.camiyoca.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.res.Configuration;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;

import androidx.appcompat.view.ContextThemeWrapper;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.camiyoca.app.mission.MissionType;
import com.camiyoca.app.ui.DesignLayout;
import com.camiyoca.app.ui.Screen;

import org.junit.Test;
import org.junit.runner.RunWith;

/** Setiap layout harus bisa dibuka, dan setiap area sentuh harus punya label. */
@RunWith(AndroidJUnit4.class)
public class LayoutTest {
    private final Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();

    private DesignLayout inflate(int layout) {
        Configuration config = new Configuration(app.getResources().getConfiguration());
        config.densityDpi = 160;
        Context context = new ContextThemeWrapper(
                app.createConfigurationContext(config), R.style.Theme_CamiYoca);
        DesignLayout view = (DesignLayout) LayoutInflater.from(context)
                .inflate(layout, new FrameLayout(context), false);
        view.measure(View.MeasureSpec.makeMeasureSpec(390, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(844, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, 390, 844);
        return view;
    }

    @Test
    public void everyScreenOpensWithLabelledButtons() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            for (Screen screen : Screen.values()) {
                DesignLayout view = inflate(screen.layout);
                assertTrue(screen + " kosong", view.getChildCount() > 0);
                for (int i = 0; i < view.getChildCount(); i++) {
                    View child = view.getChildAt(i);
                    if (!child.isClickable() || child.onCheckIsTextEditor()) continue;
                    assertTrue(screen + " punya tombol tanpa label",
                            child.getContentDescription() != null);
                    assertTrue(screen + " punya tombol terlalu kecil: " + child.getContentDescription(),
                            child.getWidth() >= 48 && child.getHeight() >= 48);
                }
            }
        });
    }

    @Test
    public void thereAreTenMissions() {
        assertEquals(10, MissionType.values().length);
    }
}
