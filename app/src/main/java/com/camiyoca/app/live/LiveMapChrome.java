package com.camiyoca.app.live;

import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import com.camiyoca.app.R;
import com.camiyoca.app.ui.DesignLayout;
import com.camiyoca.app.ui.Screen;

/**
 * Menyiapkan layar DesignLayout berbasis peta agar peta ilustrasi statis disembunyikan
 * dan Google Maps live tampil di balik top bar serta bottom sheet referensi CamiYoca.
 */
final class LiveMapChrome {
    private LiveMapChrome() {}

    static boolean isMapScreen(Screen screen) {
        if (screen == null) return false;
        switch (screen) {
            case DRAW:
            case ZONE:
            case ZONE_MAP:
            case HOLD:
            case RUN:
            case HUNT:
            case WAVE:
            case HIDDEN:
            case BLIND:
            case ROYALE:
            case NEAR:
            case FREE:
            case WARN:
            case HUNTER_EDGE:
            case HUNTER_OUTSIDE:
            case HUNTER_INSIDE:
            case RUNNER_EDGE:
            case RUNNER_OUTSIDE:
            case RUNNER_INSIDE:
            case THAW:
            case UNFROZEN:
            case OUT:
            case ZONE_OUT:
            case WATCH_END:
            case CREW_MAP:
            case CREW_READY:
            case SPIRIT_MAP:
            case SPIRIT_READY:
            case IMP_LOCK:
            case IMP_HUNT:
            case IMP_REST:
            case MEETING:
            case VOTE_TIE:
            case VOTE_SKIPPED:
            case CREW_TAGGED:
                return true;
            default:
                return false;
        }
    }

    /** Batas atas area peta yang terlihat (dalam satuan desain 390x844). */
    static float mapTopDesignY(Screen screen) {
        switch (screen) {
            case DRAW:
            case ZONE:
                return 154f;
            case ZONE_MAP:
                return 172f;
            default:
                return 228f;
        }
    }

    /** Batas bawah area peta yang terlihat (dalam satuan desain 390x844). */
    static float mapBottomDesignY(Screen screen) {
        switch (screen) {
            case DRAW:
                return 570f;
            case ZONE:
                return 606f;
            case ZONE_MAP:
                return 666f;
            default:
                return 620f;
        }
    }

    /**
     * Menyembunyikan elemen peta ilustrasi statis (Taman Mentari, label Jl. Cempaka,
     * lingkaran & pin contoh) sembari mempertahankan HUD atas, pil status, dan panel bawah.
     */
    static void stripStaticMap(DesignLayout view, Screen screen) {
        view.setBackground(null);
        String street = view.getResources().getString(R.string.jl_cempaka);
        String field = view.getResources().getString(R.string.lapangan);
        String kamu = view.getResources().getString(R.string.kamu);

        float sheetTop = mapBottomDesignY(screen);
        float dp = view.dp(1);

        // Sembunyikan grup elemen contoh di peta (pin radar statis, target misi statis, panah statis).
        hideGroup(view, "trail");
        hideGroup(view, "target");
        hideGroup(view, "self");
        for (View v : view.group("revealed")) {
            if (v.getId() != R.id.sapuan_radar) v.setVisibility(View.GONE);
        }

        for (int i = 0; i < view.getChildCount(); i++) {
            View child = view.getChildAt(i);
            int id = child.getId();

            // Child 0 pada semua layout peta adalah ImageView ilustrasi Taman Mentari 390x844.
            if (i == 0 && child instanceof ImageView) {
                child.setVisibility(View.GONE);
                continue;
            }

            // Panel bawah dibuat clickable agar sentuhan pada bottom sheet tidak tembus ke Google Maps.
            float bottomY = view.bottomOf(child);
            float height = child.getLayoutParams().height / dp;
            float topY = bottomY - height;
            float width = view.widthOf(child);
            if (width >= 380 && topY >= sheetTop - 4 && topY < 700 && !(child instanceof TextView)) {
                child.setClickable(true);
            }
            // HUD card atas juga menahan sentuhan agar klik pada kartu tidak menggeser peta.
            if (width >= 350 && topY >= 46 && topY <= 56 && height >= 110 && height <= 140) {
                child.setClickable(true);
            }

            if (id == R.id.batas_zona || id == R.id.garis_radius || id == R.id.ujung_radius
                    || id == R.id.lokasi_saya || id == R.id.penanda || id == R.id.arah_kamu
                    || id == R.id.arah_kembali) {
                child.setVisibility(View.GONE);
                continue;
            }

            if (child instanceof TextView) {
                CharSequence text = ((TextView) child).getText();
                if (street.contentEquals(text) || field.contentEquals(text)) {
                    child.setVisibility(View.GONE);
                    continue;
                }
                // Label "Kamu" statis di tengah peta (di antara top bar dan bottom sheet).
                if (kamu.contentEquals(text) && topY > 200 && topY < sheetTop) {
                    child.setVisibility(View.GONE);
                    continue;
                }
                // Pil "Radius 100 m" statis di tengah screen_draw (Google Maps menggambar pil radius live).
                if (screen == Screen.DRAW && topY > 300 && topY < 420) {
                    child.setVisibility(View.GONE);
                    continue;
                }
            }

            // Latar pil/halo/ikon statis di area tengah peta pada DRAW, ZONE, ZONE_MAP, dan match map.
            if (id == View.NO_ID && topY > 235 && topY < sheetTop - 16) {
                if (screen == Screen.DRAW && topY >= 330 && topY <= 415) {
                    child.setVisibility(View.GONE);
                } else if ((screen == Screen.ZONE || screen == Screen.ZONE_MAP) && topY >= 350 && topY <= 460) {
                    child.setVisibility(View.GONE);
                } else if (screen == Screen.IMP_LOCK && topY >= 235 && topY <= 540 && width < 100) {
                    child.setVisibility(View.GONE);
                } else if (screen != Screen.WATCH_END && screen != Screen.THAW
                        && screen != Screen.OUT && screen != Screen.ZONE_OUT
                        && screen != Screen.MEETING && screen != Screen.VOTE_TIE
                        && screen != Screen.VOTE_SKIPPED && screen != Screen.CREW_TAGGED
                        && screen != Screen.IMP_HUNT
                        && topY >= 360 && topY <= 560 && width <= 85) {
                    child.setVisibility(View.GONE);
                }
            }
        }
    }

    private static void hideGroup(DesignLayout view, String name) {
        for (View v : view.group(name)) v.setVisibility(View.GONE);
    }
}
