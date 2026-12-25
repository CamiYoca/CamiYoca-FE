package com.camiyoca.app.mission;

import androidx.annotation.DrawableRes;
import androidx.annotation.LayoutRes;
import androidx.annotation.StringRes;

import com.camiyoca.app.R;

/** Sepuluh misi. Urutannya sama dengan nomor misi di layar latihan. */
public enum MissionType {
    SIGNAL(R.layout.mission_sinyal, R.drawable.nama_misi_sinyal, R.drawable.art_device_check, R.string.sambungkan_sinyal),
    FREQUENCY(R.layout.mission_frekuensi, R.drawable.nama_misi_frekuensi, R.drawable.art_ping_waves, R.string.kunci_frekuensi),
    WIRE(R.layout.mission_kabel, R.drawable.nama_misi_kabel, R.drawable.art_wire, R.string.sambungkan_kabel),
    MEMORY(R.layout.mission_urutan, R.drawable.nama_misi_urutan, R.drawable.art_memory, R.string.ingat_urutan),
    GAUGE(R.layout.mission_radar, R.drawable.nama_misi_radar, R.drawable.art_scanner, R.string.kalibrasi_radar),
    PUZZLE(R.layout.mission_fragmen, R.drawable.nama_misi_fragmen, R.drawable.art_jigsaw, R.string.susun_fragmen),
    FISH(R.layout.mission_ikan, R.drawable.nama_misi_ikan, R.drawable.art_net, R.string.tangkap_ikan),
    SAFE(R.layout.mission_brankas, R.drawable.nama_misi_brankas, R.drawable.art_vault, R.string.buka_brankas),
    ODD(R.layout.mission_berbeda, R.drawable.nama_misi_berbeda, R.drawable.art_odd, R.string.cari_yang_berbeda),
    BUBBLE(R.layout.mission_gelembung, R.drawable.nama_misi_gelembung, R.drawable.art_bubble, R.string.urutkan_gelembung);

    @LayoutRes public final int layout;
    @DrawableRes public final int title;
    @DrawableRes public final int art;
    @StringRes public final int label;

    MissionType(int layout, int title, int art, int label) {
        this.layout = layout;
        this.title = title;
        this.art = art;
        this.label = label;
    }

    public Mission create() {
        switch (this) {
            case SIGNAL:
                return new ChoiceMission(1, R.string.mission_code_wrong);
            case FREQUENCY:
                return new ChoiceMission(2, R.string.mission_frequency_wrong);
            case ODD:
                return new ChoiceMission(3, R.string.mission_odd_wrong);
            case WIRE:
                return new WireMission();
            case MEMORY:
                return new MemoryMission();
            case GAUGE:
                return new GaugeMission();
            case PUZZLE:
                return new PuzzleMission();
            case FISH:
                return new FishMission();
            case SAFE:
                return new SafeMission();
            case BUBBLE:
                return new BubbleMission();
            default:
                throw new IllegalStateException("Misi belum dibuat: " + this);
        }
    }
}
