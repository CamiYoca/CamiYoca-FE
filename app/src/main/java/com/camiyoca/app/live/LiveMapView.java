package com.camiyoca.app.live;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Point;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.location.Location;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import com.camiyoca.app.R;
import com.camiyoca.app.game.Player;
import com.camiyoca.app.mission.MissionType;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.MapsInitializer;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.Projection;
import com.google.android.gms.maps.model.BitmapDescriptor;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.Circle;
import com.google.android.gms.maps.model.CircleOptions;
import com.google.android.gms.maps.model.Dash;
import com.google.android.gms.maps.model.Dot;
import com.google.android.gms.maps.model.Gap;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.MapStyleOptions;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.PatternItem;
import com.google.android.gms.maps.model.Polyline;
import com.google.android.gms.maps.model.PolylineOptions;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/** Peta Google Maps layar penuh bergaya CamiYoca untuk pengaturan zona dan arena ronde. */
final class LiveMapView extends FrameLayout implements OnMapReadyCallback {
    private static final String MAP_STATE_KEY = "camiyoca_map_state";

    static final int TONE_NORMAL = 0;
    static final int TONE_EDGE = 1;
    static final int TONE_OUTSIDE = 2;
    static final int TONE_INSIDE = 3;

    // Gaya peta cerah ala Taman Mentari: jalan biru lembut, taman hijau pastel, air biru cerah, bebas label POI ramai.
    private static final String CAMIYOCA_MAP_STYLE = "["
            + "{\"elementType\":\"geometry\",\"stylers\":[{\"color\":\"#f2f6fd\"}]},"
            + "{\"elementType\":\"labels.text.fill\",\"stylers\":[{\"color\":\"#3f5578\"}]},"
            + "{\"elementType\":\"labels.text.stroke\",\"stylers\":[{\"color\":\"#ffffff\"},{\"weight\":3}]},"
            + "{\"featureType\":\"poi\",\"elementType\":\"labels\",\"stylers\":[{\"visibility\":\"off\"}]},"
            + "{\"featureType\":\"poi.park\",\"elementType\":\"geometry\",\"stylers\":[{\"color\":\"#c6ebd1\"}]},"
            + "{\"featureType\":\"road\",\"elementType\":\"geometry\",\"stylers\":[{\"color\":\"#ffffff\"}]},"
            + "{\"featureType\":\"road\",\"elementType\":\"geometry.stroke\",\"stylers\":[{\"color\":\"#dde7f7\"}]},"
            + "{\"featureType\":\"road.highway\",\"elementType\":\"geometry\",\"stylers\":[{\"color\":\"#e8f0fe\"}]},"
            + "{\"featureType\":\"road.highway\",\"elementType\":\"geometry.stroke\",\"stylers\":[{\"color\":\"#c7daf7\"}]},"
            + "{\"featureType\":\"water\",\"elementType\":\"geometry\",\"stylers\":[{\"color\":\"#7cc8fb\"}]},"
            + "{\"featureType\":\"water\",\"elementType\":\"labels.text.fill\",\"stylers\":[{\"color\":\"#1a5aa8\"}]},"
            + "{\"featureType\":\"transit\",\"stylers\":[{\"visibility\":\"off\"}]}"
            + "]";

    private static final List<PatternItem> TRAIL_PATTERN = Arrays.asList(new Dot(), new Gap(14f));
    private static final List<PatternItem> RING_DASH = Arrays.asList(new Dash(18f), new Gap(10f));

    private MapView mapView;
    private Bundle savedMapState;
    private boolean resumed, destroyed;
    private final Runnable loadMap = this::createVisibleMap;
    private final TextView placeholder;
    private final float dp;
    private final Map<String, BitmapDescriptor> iconCache = new HashMap<>();

    private GoogleMap map;
    private Circle zoneCircle;
    private Polyline radiusLine, missionTrail;
    private Marker centerDotMarker, radiusEndMarker, radiusPillMarker, selfMarker, missionMarker;
    private final List<Marker> radarMarkers = new ArrayList<>();
    private BiConsumer<Double, Double> onPickCenter;
    private Runnable onCameraMoved;

    private boolean created, locationGranted, nativeLocationEnabled, cameraPositioned;
    private boolean editorPanMode, userPanning;
    private double editorLat, editorLng;
    private int editorRadius = 100;
    private int padTop, padBottom;
    private Runnable pendingRender;

    LiveMapView(Context context) {
        super(context);
        dp = context.getResources().getDisplayMetrics().density;
        setBackgroundColor(0xffeaf3ff);

        placeholder = new TextView(context);
        placeholder.setText("Memuat peta…");
        placeholder.setTextColor(context.getColor(R.color.ink_soft));
        placeholder.setTextSize(14);
        placeholder.setGravity(Gravity.CENTER);
        addView(placeholder, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

    }

    void dispatchCreate(Bundle savedInstanceState) {
        if (savedInstanceState != null) savedMapState = savedInstanceState.getBundle(MAP_STATE_KEY);
    }

    void setMapVisible(boolean visible) {
        setVisibility(visible ? VISIBLE : INVISIBLE);
        removeCallbacks(loadMap);
        if (visible && resumed && !created) post(loadMap);
    }

    // Jangan inisialisasi renderer Google Maps selama masuk room atau menunggu di lobi.
    // Render terakhir disimpan di pendingRender sampai onMapReady.
    private void createVisibleMap() {
        if (created || destroyed || !resumed || getVisibility() != VISIBLE) return;
        try {
            MapsInitializer.initialize(getContext().getApplicationContext());
            mapView = new MapView(getContext());
            addView(mapView, 0, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            mapView.onCreate(savedMapState);
            savedMapState = null;
            created = true;
            mapView.onStart();
            mapView.onResume();
            mapView.getMapAsync(this);
        } catch (RuntimeException unavailable) {
            placeholder.setText("Peta belum tersedia di perangkat ini.");
        }
    }

    void dispatchStart() { if (created) mapView.onStart(); }
    void dispatchResume() {
        resumed = true;
        if (created) mapView.onResume();
        else if (getVisibility() == VISIBLE) post(loadMap);
    }
    void dispatchPause() {
        resumed = false;
        removeCallbacks(loadMap);
        if (created) mapView.onPause();
    }
    void dispatchStop() { if (created) mapView.onStop(); }
    void dispatchLowMemory() { if (created) mapView.onLowMemory(); }

    void dispatchDestroy() {
        destroyed = true;
        removeCallbacks(loadMap);
        pendingRender = null;
        if (created) {
            mapView.onDestroy();
            created = false;
        }
        map = null;
        zoneCircle = null;
        radiusLine = missionTrail = null;
        centerDotMarker = radiusEndMarker = radiusPillMarker = selfMarker = missionMarker = null;
        radarMarkers.clear();
        iconCache.clear();
    }

    void dispatchSaveInstanceState(Bundle outState) {
        if (!created) {
            if (savedMapState != null) outState.putBundle(MAP_STATE_KEY, savedMapState);
            return;
        }
        Bundle mapBundle = outState.getBundle(MAP_STATE_KEY);
        if (mapBundle == null) {
            mapBundle = new Bundle();
            outState.putBundle(MAP_STATE_KEY, mapBundle);
        }
        mapView.onSaveInstanceState(mapBundle);
    }

    void setLocationPermissionGranted(boolean granted) {
        locationGranted = granted;
        applyMyLocation();
    }

    void setOnPickCenter(BiConsumer<Double, Double> listener) {
        onPickCenter = listener;
    }

    void setOnCameraMoved(Runnable listener) {
        onCameraMoved = listener;
    }

    void resetCamera() {
        cameraPositioned = false;
    }

    void setViewportPadding(int topPx, int bottomPx) {
        if (padTop == topPx && padBottom == bottomPx) return;
        padTop = Math.max(0, topPx);
        padBottom = Math.max(0, bottomPx);
        if (map != null) map.setPadding(0, padTop, 0, padBottom);
    }

    Point project(double lat, double lng) {
        if (map == null) return null;
        Projection projection = map.getProjection();
        return projection == null ? null : projection.toScreenLocation(new LatLng(lat, lng));
    }

    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        if (destroyed) return;
        map = googleMap;
        placeholder.setVisibility(GONE);
        map.setMapType(GoogleMap.MAP_TYPE_NORMAL);
        try {
            map.setMapStyle(new MapStyleOptions(CAMIYOCA_MAP_STYLE));
        } catch (Exception ignored) {
            // Gunakan gaya peta bawaan bila style tidak didukung.
        }
        map.getUiSettings().setCompassEnabled(false);
        map.getUiSettings().setZoomControlsEnabled(false);
        map.getUiSettings().setMapToolbarEnabled(false);
        map.getUiSettings().setMyLocationButtonEnabled(false);
        map.getUiSettings().setRotateGesturesEnabled(false);
        map.getUiSettings().setTiltGesturesEnabled(false);
        map.setPadding(0, padTop, 0, padBottom);
        map.setOnMapClickListener(latLng -> {
            if (editorPanMode) {
                userPanning = false;
                editorLat = latLng.latitude;
                editorLng = latLng.longitude;
                updateEditorGraphics(latLng, editorRadius);
                map.animateCamera(CameraUpdateFactory.newLatLng(latLng));
            }
            if (onPickCenter != null) onPickCenter.accept(latLng.latitude, latLng.longitude);
        });
        map.setOnCameraMoveStartedListener(reason -> {
            if (editorPanMode) {
                userPanning = (reason == GoogleMap.OnCameraMoveStartedListener.REASON_GESTURE);
            } else {
                userPanning = false;
            }
        });
        map.setOnCameraMoveListener(() -> {
            if (editorPanMode && userPanning && map != null) {
                LatLng target = map.getCameraPosition().target;
                editorLat = target.latitude;
                editorLng = target.longitude;
                updateEditorGraphics(target, editorRadius);
            }
            if (onCameraMoved != null) onCameraMoved.run();
        });
        map.setOnCameraIdleListener(() -> {
            if (editorPanMode && userPanning && map != null) {
                userPanning = false;
                LatLng target = map.getCameraPosition().target;
                editorLat = target.latitude;
                editorLng = target.longitude;
                updateEditorGraphics(target, editorRadius);
                if (onPickCenter != null) onPickCenter.accept(target.latitude, target.longitude);
            }
        });
        applyMyLocation();
        if (pendingRender != null) {
            Runnable task = pendingRender;
            pendingRender = null;
            task.run();
        }
    }

    @SuppressLint("MissingPermission")
    private void applyMyLocation() {
        if (map == null) return;
        try {
            map.setMyLocationEnabled(locationGranted && nativeLocationEnabled);
            map.getUiSettings().setMyLocationButtonEnabled(false);
        } catch (SecurityException ignored) {
            // Izin lokasi belum diberikan.
        }
    }

    private void setNativeLocationVisible(boolean visible) {
        if (nativeLocationEnabled == visible) return;
        nativeLocationEnabled = visible;
        applyMyLocation();
    }

    /** Tampilan Atur Zona (C3): lingkaran biru, titik pusat, garis jari-jari, dan pil Radius. */
    void renderZoneEditor(double lat, double lng, int radiusMeters, Location selfFix, boolean recenter) {
        editorPanMode = true;
        editorRadius = radiusMeters;
        if (map == null) {
            editorLat = lat;
            editorLng = lng;
            pendingRender = () -> renderZoneEditor(lat, lng, radiusMeters, selfFix, true);
            return;
        }
        clearMatchLayers();
        setNativeLocationVisible(true);
        if (userPanning && !recenter) {
            // Jangan tarik balik lingkaran ke titik lama saat jari pengguna sedang menggeser peta.
            updateEditorGraphics(new LatLng(editorLat, editorLng), radiusMeters);
            return;
        }
        editorLat = lat;
        editorLng = lng;
        LatLng center = new LatLng(lat, lng);
        updateEditorGraphics(center, radiusMeters);
        if (recenter || !cameraPositioned) {
            userPanning = false;
            frameZone(center, radiusMeters);
            cameraPositioned = true;
        }
    }

    private void updateEditorGraphics(LatLng center, int radiusMeters) {
        updateZoneCircle(center, radiusMeters, TONE_NORMAL, false);

        double cosLat = Math.max(0.2, Math.cos(Math.toRadians(center.latitude)));
        double edgeLng = center.longitude + (radiusMeters / (111_320.0 * cosLat));
        LatLng eastEdge = new LatLng(center.latitude, edgeLng);

        if (radiusLine == null) {
            radiusLine = map.addPolyline(new PolylineOptions()
                    .add(center, eastEdge)
                    .color(0xff165bd6)
                    .width(2.2f * dp)
                    .zIndex(5f));
        } else {
            radiusLine.setPoints(Arrays.asList(center, eastEdge));
            radiusLine.setVisible(true);
        }

        centerDotMarker = upsertMarker(centerDotMarker, center, centerDotIcon(), 0.5f, 0.5f, 8f);
        radiusEndMarker = upsertMarker(radiusEndMarker, eastEdge, radiusEndIcon(), 0.5f, 0.5f, 8f);

        LatLng pillPos = new LatLng(center.latitude + (radiusMeters * 0.28) / 111_320.0, center.longitude);
        radiusPillMarker = upsertMarker(radiusPillMarker, pillPos,
                radiusPillIcon(radiusMeters), 0.5f, 1.0f, 10f);
    }

    /** Tampilan Zona Siap (C4) dan Peta Zona (ZONE_MAP): lingkaran + avatar Kamu di peta. */
    void renderZonePreview(double lat, double lng, int radiusMeters, Location selfFix,
                           boolean dashedBoundary, boolean recenter) {
        editorPanMode = false;
        userPanning = false;
        if (map == null) {
            pendingRender = () -> renderZonePreview(lat, lng, radiusMeters, selfFix, dashedBoundary, true);
            return;
        }
        clearEditorLayers();
        clearRadarAndMission();
        setNativeLocationVisible(false);
        LatLng center = new LatLng(lat, lng);
        updateZoneCircle(center, radiusMeters, TONE_NORMAL, dashedBoundary);

        boolean shifted = false;
        if (selfFix != null) {
            float[] dist = new float[1];
            Location.distanceBetween(lat, lng, selfFix.getLatitude(), selfFix.getLongitude(), dist);
            shifted = dist[0] > 15f;
        }
        if (shifted) {
            centerDotMarker = upsertMarker(centerDotMarker, center, centerDotIcon(), 0.5f, 0.5f, 8f);
        }
        LatLng selfPos = selfFix != null ? new LatLng(selfFix.getLatitude(), selfFix.getLongitude()) : center;
        selfMarker = upsertMarker(selfMarker, selfPos, previewFishIcon(), 0.5f, 0.45f, 9f);

        if (recenter || !cameraPositioned) {
            frameZone(center, radiusMeters);
            cameraPositioned = true;
        }
    }

    /** Tampilan peta selama ronde berlangsung. */
    void renderMatch(JSONObject game, Map<String, JSONObject> members, Location selfFix,
                     String selfRole, int zoneTone, boolean recenter) {
        editorPanMode = false;
        userPanning = false;
        if (game == null) return;
        if (map == null) {
            pendingRender = () -> renderMatch(game, members, selfFix, selfRole, zoneTone, true);
            return;
        }
        clearEditorLayers();
        setNativeLocationVisible(false);
        JSONObject zone = game.optJSONObject("zone");
        if (zone == null) return;
        LatLng center = new LatLng(zone.optDouble("lat"), zone.optDouble("lng"));
        double radius = zone.optDouble("radius", 50);
        updateZoneCircle(center, radius, zoneTone, false);

        if (selfFix != null) {
            LatLng me = new LatLng(selfFix.getLatitude(), selfFix.getLongitude());
            selfMarker = upsertMarker(selfMarker, me, selfRoleBadgeIcon(selfRole), 0.5f, 0.44f, 10f);
        } else if (selfMarker != null) {
            selfMarker.setVisible(false);
        }

        // Titik misi Impostor
        JSONObject mission = game.optJSONObject("mission");
        if (mission != null) {
            LatLng mPos = new LatLng(mission.optDouble("lat"), mission.optDouble("lng"));
            int missionId = mission.optInt("missionId", 1);
            int distM = selfFix == null ? -1 : Math.round(selfFix.distanceTo(LiveLocation.point(mission)));
            missionMarker = upsertMarker(missionMarker, mPos, missionBadgeIcon(missionId, distM), 0.5f, 0.62f, 9f);
            if (selfFix != null) {
                LatLng me = new LatLng(selfFix.getLatitude(), selfFix.getLongitude());
                if (missionTrail == null) {
                    missionTrail = map.addPolyline(new PolylineOptions()
                            .add(me, mPos)
                            .color(0xff7246c9)
                            .width(4.5f * dp)
                            .pattern(TRAIL_PATTERN)
                            .zIndex(4f));
                } else {
                    missionTrail.setPoints(Arrays.asList(me, mPos));
                    missionTrail.setVisible(true);
                }
            } else if (missionTrail != null) {
                missionTrail.setVisible(false);
            }
        } else {
            if (missionMarker != null) missionMarker.setVisible(false);
            if (missionTrail != null) missionTrail.setVisible(false);
        }

        // Pin ikan Runner selama Radar aktif
        for (Marker marker : radarMarkers) marker.remove();
        radarMarkers.clear();
        JSONArray radar = game.optJSONArray("radar");
        if (radar != null) {
            for (int i = 0; i < radar.length(); i++) {
                JSONObject pin = radar.optJSONObject(i);
                if (pin == null) continue;
                String id = pin.optString("id");
                JSONObject member = members == null ? null : members.get(id);
                int avatar = member == null ? (i % 6) : member.optInt("avatar", i % 6);
                String name = member == null ? "Runner" : member.optString("name", "Runner");
                Marker marker = map.addMarker(new MarkerOptions()
                        .position(new LatLng(pin.optDouble("lat"), pin.optDouble("lng")))
                        .title(name)
                        .anchor(0.5f, 1.0f)
                        .zIndex(12f)
                        .icon(fishPinIcon(avatar)));
                if (marker != null) radarMarkers.add(marker);
            }
        }

        if (recenter || !cameraPositioned) {
            frameZone(center, radius);
            cameraPositioned = true;
        }
    }

    private Marker upsertMarker(Marker current, LatLng pos, BitmapDescriptor icon,
                                float anchorU, float anchorV, float zIndex) {
        if (current == null) {
            return map.addMarker(new MarkerOptions()
                    .position(pos)
                    .anchor(anchorU, anchorV)
                    .zIndex(zIndex)
                    .icon(icon));
        }
        current.setPosition(pos);
        current.setIcon(icon);
        current.setAnchor(anchorU, anchorV);
        current.setVisible(true);
        return current;
    }

    private void updateZoneCircle(LatLng center, double radius, int tone, boolean dashed) {
        int stroke;
        int fill;
        switch (tone) {
            case TONE_EDGE:
                stroke = 0xffd97706;
                fill = 0x22f59e0b;
                break;
            case TONE_OUTSIDE:
                stroke = 0xffd62839;
                fill = 0x26ef4444;
                break;
            case TONE_INSIDE:
                stroke = 0xff087451;
                fill = 0x2210b981;
                break;
            default:
                stroke = 0xff165bd6;
                fill = 0x221a66f4;
                break;
        }
        if (zoneCircle == null) {
            CircleOptions opts = new CircleOptions()
                    .center(center)
                    .radius(radius)
                    .strokeColor(stroke)
                    .strokeWidth(3f * dp)
                    .fillColor(fill)
                    .zIndex(2f);
            if (dashed) opts.strokePattern(RING_DASH);
            zoneCircle = map.addCircle(opts);
        } else {
            zoneCircle.setCenter(center);
            zoneCircle.setRadius(radius);
            zoneCircle.setStrokeColor(stroke);
            zoneCircle.setFillColor(fill);
            zoneCircle.setStrokePattern(dashed ? RING_DASH : null);
            zoneCircle.setVisible(true);
        }
    }

    private void clearEditorLayers() {
        if (radiusLine != null) radiusLine.setVisible(false);
        if (centerDotMarker != null) centerDotMarker.setVisible(false);
        if (radiusEndMarker != null) radiusEndMarker.setVisible(false);
        if (radiusPillMarker != null) radiusPillMarker.setVisible(false);
    }

    private void clearRadarAndMission() {
        if (missionMarker != null) missionMarker.setVisible(false);
        if (missionTrail != null) missionTrail.setVisible(false);
        for (Marker marker : radarMarkers) marker.remove();
        radarMarkers.clear();
    }

    private void clearMatchLayers() {
        if (selfMarker != null) selfMarker.setVisible(false);
        clearRadarAndMission();
    }

    private void frameZone(LatLng center, double radiusMeters) {
        double padMeters = Math.max(radiusMeters * 1.28, 60.0);
        double dLat = padMeters / 111_320.0;
        double cosLat = Math.max(0.2, Math.cos(Math.toRadians(center.latitude)));
        double dLng = padMeters / (111_320.0 * cosLat);
        LatLngBounds bounds = new LatLngBounds(
                new LatLng(center.latitude - dLat, center.longitude - dLng),
                new LatLng(center.latitude + dLat, center.longitude + dLng));
        int availW = getWidth();
        int availH = getHeight() - padTop - padBottom;
        if (availW > Math.round(80 * dp) && availH > Math.round(80 * dp)) {
            try {
                map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, Math.round(22 * dp)));
                return;
            } catch (IllegalStateException ignored) {
                // Fallback ke zoom statis jika tata letak belum selesai.
            }
        }
        float zoom = radiusMeters <= 50 ? 18.0f : radiusMeters <= 75 ? 17.4f : 16.9f;
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(center, zoom));
    }

    // Pembuatan ikon marker bergaya CamiYoca

    private BitmapDescriptor centerDotIcon() {
        return iconCache.computeIfAbsent("center_dot", k -> {
            int s = px(38);
            Bitmap bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0x451a66f4);
            c.drawCircle(s / 2f, s / 2f, s * 0.48f, p);
            p.setColor(Color.WHITE);
            c.drawCircle(s / 2f, s / 2f, px(10), p);
            p.setColor(0xff165bd6);
            c.drawCircle(s / 2f, s / 2f, px(7), p);
            return BitmapDescriptorFactory.fromBitmap(bmp);
        });
    }

    private BitmapDescriptor radiusEndIcon() {
        return iconCache.computeIfAbsent("radius_end", k -> {
            int s = px(14);
            Bitmap bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(Color.WHITE);
            c.drawCircle(s / 2f, s / 2f, s * 0.46f, p);
            p.setColor(0xff165bd6);
            c.drawCircle(s / 2f, s / 2f, s * 0.28f, p);
            return BitmapDescriptorFactory.fromBitmap(bmp);
        });
    }

    private BitmapDescriptor radiusPillIcon(int meters) {
        return iconCache.computeIfAbsent("pill_" + meters, k -> {
            int w = px(118), h = px(32);
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            RectF rect = new RectF(px(2), px(2), w - px(2), h - px(2));
            p.setColor(0xf8ffffff);
            c.drawRoundRect(rect, h / 2f, h / 2f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(px(1.5f));
            p.setColor(0xffbfd6fa);
            c.drawRoundRect(rect, h / 2f, h / 2f, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xff154bad);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(px(13.5f));
            p.setTypeface(font(R.font.nunito_sans_extrabold));
            Paint.FontMetrics fm = p.getFontMetrics();
            float baseline = h / 2f - (fm.ascent + fm.descent) / 2f;
            c.drawText("Radius " + meters + " m", w / 2f, baseline, p);
            return BitmapDescriptorFactory.fromBitmap(bmp);
        });
    }

    private BitmapDescriptor previewFishIcon() {
        return iconCache.computeIfAbsent("preview_fish", k -> {
            int w = px(78), h = px(100);
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            float cx = w / 2f, cy = px(36);
            p.setColor(0x33165bd6);
            c.drawCircle(cx, cy, px(34), p);
            p.setColor(Color.WHITE);
            c.drawCircle(cx, cy, px(26), p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(px(2.5f));
            p.setColor(0xff165bd6);
            c.drawCircle(cx, cy, px(25), p);
            drawDrawable(c, R.drawable.art_runner, Math.round(cx - px(22)), Math.round(cy - px(22)),
                    px(44), px(44));
            drawKamuPill(c, cx, px(72), Color.WHITE, 0xff142344, 0xffd4deef);
            return BitmapDescriptorFactory.fromBitmap(bmp);
        });
    }

    private BitmapDescriptor selfRoleBadgeIcon(String role) {
        String key = "self_" + (role == null ? "runner" : role);
        return iconCache.computeIfAbsent(key, k -> {
            int accent = "hunter".equals(role) ? 0xffd94e0c
                    : "impostor".equals(role) ? 0xff6334b6
                    : "ghost".equals(role) ? 0xff7b58c8 : 0xff165bd6;
            int halo = (accent & 0x00ffffff) | 0x33000000;
            int w = px(76), h = px(88);
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            float cx = w / 2f, cy = px(28);
            p.setColor(halo);
            c.drawCircle(cx, cy, px(26), p);
            p.setColor(Color.WHITE);
            c.drawCircle(cx, cy, px(21), p);
            p.setColor(accent);
            c.drawCircle(cx, cy, px(17.5f), p);

            Path arrow = new Path();
            arrow.moveTo(cx, cy - px(10));
            arrow.lineTo(cx + px(7.5f), cy + px(8));
            arrow.lineTo(cx, cy + px(4));
            arrow.lineTo(cx - px(7.5f), cy + px(8));
            arrow.close();
            p.setColor(Color.WHITE);
            c.drawPath(arrow, p);

            drawKamuPill(c, cx, px(56), 0xff142344, Color.WHITE, 0xff142344);
            return BitmapDescriptorFactory.fromBitmap(bmp);
        });
    }

    private void drawKamuPill(Canvas c, float cx, float top, int bg, int fg, int stroke) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float pw = px(62), ph = px(24);
        RectF pill = new RectF(cx - pw / 2f, top, cx + pw / 2f, top + ph);
        p.setColor(bg);
        c.drawRoundRect(pill, ph / 2f, ph / 2f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(px(1.2f));
        p.setColor(stroke);
        c.drawRoundRect(pill, ph / 2f, ph / 2f, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(fg);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(px(12.5f));
        p.setTypeface(font(R.font.nunito_sans_extrabold));
        Paint.FontMetrics fm = p.getFontMetrics();
        float baseline = pill.centerY() - (fm.ascent + fm.descent) / 2f;
        c.drawText("Kamu", cx, baseline, p);
    }

    private BitmapDescriptor fishPinIcon(int avatar) {
        return iconCache.computeIfAbsent("pin_" + avatar, k -> {
            int w = px(44), h = px(55);
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            drawDrawable(c, Player.pin(avatar), 0, 0, w, h);
            return BitmapDescriptorFactory.fromBitmap(bmp);
        });
    }

    private BitmapDescriptor missionBadgeIcon(int missionId, int distanceMeters) {
        int clamped = Math.max(1, Math.min(MissionType.values().length, missionId));
        String label = distanceMeters < 0 ? "Misi" : distanceMeters + " m";
        String key = "mission_" + clamped + "_" + label;
        return iconCache.computeIfAbsent(key, k -> {
            int w = px(82), h = px(106);
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            float cx = w / 2f;

            // Pil jarak di atas ikon misi
            RectF dist = new RectF(cx - px(34), px(2), cx + px(34), px(28));
            p.setColor(0xff142344);
            c.drawRoundRect(dist, px(13), px(13), p);
            p.setColor(Color.WHITE);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(px(13));
            p.setTypeface(font(R.font.nunito_sans_black));
            Paint.FontMetrics fm = p.getFontMetrics();
            c.drawText(label, cx, dist.centerY() - (fm.ascent + fm.descent) / 2f, p);

            // Lencana lingkaran ungu + ikon misi
            float cy = px(68);
            p.setColor(0x286334b6);
            c.drawCircle(cx, cy + px(2), px(34), p);
            p.setColor(Color.WHITE);
            c.drawCircle(cx, cy, px(32), p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(px(2.5f));
            p.setColor(0xff7246c9);
            c.drawCircle(cx, cy, px(30), p);
            MissionType type = MissionType.values()[clamped - 1];
            drawDrawable(c, type.art, Math.round(cx - px(24)), Math.round(cy - px(24)), px(48), px(48));
            return BitmapDescriptorFactory.fromBitmap(bmp);
        });
    }

    private void drawDrawable(Canvas c, @DrawableRes int resId, int left, int top, int w, int h) {
        Drawable d = ContextCompat.getDrawable(getContext(), resId);
        if (d == null) return;
        d.setBounds(left, top, left + w, top + h);
        d.draw(c);
    }

    private Typeface font(int resId) {
        Typeface tf = ResourcesCompat.getFont(getContext(), resId);
        return tf == null ? Typeface.DEFAULT_BOLD : tf;
    }

    private int px(float value) {
        return Math.max(1, Math.round(value * dp));
    }
}
