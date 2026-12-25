package com.camiyoca.app.impostor;

import android.view.View;
import android.widget.ImageView;

import com.camiyoca.app.R;
import com.camiyoca.app.mission.MissionType;
import com.camiyoca.app.ui.DesignLayout;
import com.camiyoca.app.ui.Screen;

import java.util.List;

/** Menaruh ikon misi, posisi pemain, dan jejak langkah sesuai misi yang sedang dituju. */
final class MissionMap {
    private static final int[][] PINS = {
            {132, 312}, {256, 460}, {207, 343}, {145, 445}, {266, 345},
            {192, 477}, {120, 387}, {248, 310}, {180, 395}, {230, 410}};

    private MissionMap() {
    }

    static void place(DesignLayout view, Screen screen, int mission) {
        boolean near = screen == Screen.CREW_READY || screen == Screen.CREW_READY_NEXT
                || screen == Screen.SPIRIT_READY;
        boolean firstPin = screen == Screen.CREW_MAP || screen == Screen.CREW_READY;
        int x = PINS[mission][0], y = PINS[mission][1];

        // Posisi yang dipakai layout sebelum digeser.
        int pinX = firstPin ? 132 : 256, pinY = firstPin ? 312 : 460;
        int selfX, selfY;
        if (near) {
            selfX = pinX + (firstPin ? 63 : -63);
            selfY = pinY + (firstPin ? 33 : -34);
        } else {
            selfX = firstPin ? 205 : 121;
            selfY = firstPin ? 484 : 314;
        }

        boolean right = x > 195;
        int youX = near ? x + (right ? -89 : 89) : right ? 115 : 274;
        int youY = near ? y - 38 : y > 389 ? 308 : 488;

        view.shiftGroup("target", x - pinX, y - pinY);
        view.shiftGroup("self", youX - selfX, youY - selfY);
        List<View> trail = view.group("trail");
        for (int i = 0; i < trail.size(); i++) {
            float ratio = .2f + i * .094f;
            view.place(trail.get(i), youX + (x - youX) * ratio - 4, youY + (y - youY) * ratio - 4, 8, 8);
        }

        MissionType type = MissionType.values()[mission];
        view.<ImageView>findViewById(R.id.ikon_misi).setImageResource(type.art);
        ImageView title = view.findViewById(R.id.judul_misi);
        title.setImageResource(type.title);
        title.setContentDescription(view.getResources().getString(type.label));
        view.place(title, 20, 645.2f, 258, 29);
    }
}
