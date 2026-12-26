package com.camiyoca.app.live;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Outline;
import android.location.Location;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.camiyoca.app.R;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.MapsInitializer;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.Circle;
import com.google.android.gms.maps.model.CircleOptions;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/** Peta interaktif Google Maps untuk pengaturan zona, pratinjau lobi, dan arena ronde. */
final class LiveMapView extends FrameLayout implements OnMapReadyCallback {
    private static final String MAP_STATE_KEY = "camiyoca_map_state";

    private final MapView mapView;
    private final TextView placeholder;
    private final float dp;
    private GoogleMap map;
    private Circle zoneCircle;
    private Marker centerMarker, missionMarker;
    private final List<Marker> radarMarkers = new ArrayList<>();
    private BiConsumer<Double, Double> onPickCenter;

    private boolean created, locationGranted, cameraPositioned;
    private double pendingLat, pendingLng, pendingRadius;
    private boolean hasPendingZone;
    private boolean showCenterMarker;
    private JSONObject pendingGame;
    private Map<String, JSONObject> pendingMembers;

    LiveMapView(Context context) {
        super(context);
        dp = context.getResources().getDisplayMetrics().density;
        setBackgroundColor(0xffe9f4ff);
        setClipToOutline(true);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), Math.round(18 * dp));
            }
        });

        placeholder = new TextView(context);
        placeholder.setText("Memuat peta Google Maps…");
        placeholder.setTextColor(context.getColor(R.color.ink_soft));
        placeholder.setTextSize(14);
        placeholder.setGravity(Gravity.CENTER);
        addView(placeholder, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        mapView = new MapView(context);
        addView(mapView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    void attachTo(ViewGroup parent, int heightDp) {
        ViewParent current = getParent();
        if (current instanceof ViewGroup) {
            if (current == parent) {
                ViewGroup.LayoutParams lp = getLayoutParams();
                int targetH = Math.round(heightDp * dp);
                if (lp != null && lp.height != targetH) {
                    lp.height = targetH;
                    setLayoutParams(lp);
                }
                return;
            }
            ((ViewGroup) current).removeView(this);
        }
        int height = Math.round(heightDp * dp);
        ViewGroup.MarginLayoutParams lp = new ViewGroup.MarginLayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, height);
        lp.topMargin = Math.round(6 * dp);
        lp.bottomMargin = Math.round(10 * dp);
        parent.addView(this, lp);
    }

    void detach() {
        ViewParent current = getParent();
        if (current instanceof ViewGroup) {
            ((ViewGroup) current).removeView(this);
        }
    }

    @Override public boolean dispatchTouchEvent(MotionEvent ev) {
        ViewParent parent = getParent();
        if (parent != null) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                parent.requestDisallowInterceptTouchEvent(true);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                parent.requestDisallowInterceptTouchEvent(false);
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    void dispatchCreate(Bundle savedInstanceState) {
        if (created) return;
        try {
            MapsInitializer.initialize(getContext().getApplicationContext());
            Bundle mapBundle = savedInstanceState == null ? null : savedInstanceState.getBundle(MAP_STATE_KEY);
            mapView.onCreate(mapBundle);
            mapView.getMapAsync(this);
            created = true;
        } catch (Throwable ignored) {
            placeholder.setText("Peta belum tersedia di perangkat ini.");
        }
    }

    void dispatchStart() { if (created) mapView.onStart(); }
    void dispatchResume() { if (created) mapView.onResume(); }
    void dispatchPause() { if (created) mapView.onPause(); }
    void dispatchStop() { if (created) mapView.onStop(); }
    void dispatchLowMemory() { if (created) mapView.onLowMemory(); }

    void dispatchDestroy() {
        if (created) {
            mapView.onDestroy();
            created = false;
        }
        map = null;
    }

    void dispatchSaveInstanceState(Bundle outState) {
        if (!created) return;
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

    void resetCamera() {
        cameraPositioned = false;
    }

    @Override public void onMapReady(@NonNull GoogleMap googleMap) {
        map = googleMap;
        placeholder.setVisibility(GONE);
        map.setMapType(GoogleMap.MAP_TYPE_NORMAL);
        map.getUiSettings().setCompassEnabled(true);
        map.getUiSettings().setZoomControlsEnabled(true);
        map.getUiSettings().setMapToolbarEnabled(false);
        map.getUiSettings().setRotateGesturesEnabled(false);
        map.setOnMapClickListener(latLng -> {
            if (onPickCenter != null) {
                onPickCenter.accept(latLng.latitude, latLng.longitude);
            }
        });
        applyMyLocation();
        if (pendingGame != null) {
            renderMatch(pendingGame, pendingMembers);
        } else if (hasPendingZone) {
            renderZone(pendingLat, pendingLng, pendingRadius, showCenterMarker, true);
        }
    }

    @SuppressLint("MissingPermission")
    private void applyMyLocation() {
        if (map == null) return;
        try {
            map.setMyLocationEnabled(locationGranted);
            map.getUiSettings().setMyLocationButtonEnabled(locationGranted);
        } catch (SecurityException ignored) {
            // Izin lokasi belum diberikan.
        }
    }

    void renderZone(double lat, double lng, double radiusMeters, boolean showPin, boolean recenter) {
        pendingGame = null;
        pendingMembers = null;
        hasPendingZone = true;
        pendingLat = lat;
        pendingLng = lng;
        pendingRadius = radiusMeters;
        showCenterMarker = showPin;
        if (map == null) return;

        clearMatchMarkers();
        LatLng center = new LatLng(lat, lng);
        updateCircle(center, radiusMeters);
        if (showPin) {
            if (centerMarker == null) {
                centerMarker = map.addMarker(new MarkerOptions()
                        .position(center)
                        .title("Pusat zona")
                        .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)));
            } else {
                centerMarker.setPosition(center);
                centerMarker.setVisible(true);
            }
        } else if (centerMarker != null) {
            centerMarker.setVisible(false);
        }
        if (recenter || !cameraPositioned) {
            frameZone(center, radiusMeters);
            cameraPositioned = true;
        }
    }

    void renderMatch(JSONObject game, Map<String, JSONObject> members) {
        pendingGame = game;
        pendingMembers = members;
        hasPendingZone = false;
        if (map == null || game == null) return;

        JSONObject zone = game.optJSONObject("zone");
        if (zone == null) return;
        LatLng center = new LatLng(zone.optDouble("lat"), zone.optDouble("lng"));
        double radius = zone.optDouble("radius", 50);
        updateCircle(center, radius);
        if (centerMarker != null) centerMarker.setVisible(false);

        JSONObject mission = game.optJSONObject("mission");
        if (mission != null) {
            LatLng pos = new LatLng(mission.optDouble("lat"), mission.optDouble("lng"));
            if (missionMarker == null) {
                missionMarker = map.addMarker(new MarkerOptions()
                        .position(pos)
                        .title("Titik misi")
                        .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)));
            } else {
                missionMarker.setPosition(pos);
                missionMarker.setVisible(true);
            }
        } else if (missionMarker != null) {
            missionMarker.setVisible(false);
        }

        for (Marker marker : radarMarkers) marker.remove();
        radarMarkers.clear();
        JSONArray radar = game.optJSONArray("radar");
        if (radar != null) {
            for (int i = 0; i < radar.length(); i++) {
                JSONObject pin = radar.optJSONObject(i);
                if (pin == null) continue;
                String id = pin.optString("id");
                JSONObject member = members == null ? null : members.get(id);
                String label = member == null ? "Pemain " + (i + 1) : member.optString("name", "Pemain");
                Marker marker = map.addMarker(new MarkerOptions()
                        .position(new LatLng(pin.optDouble("lat"), pin.optDouble("lng")))
                        .title(label)
                        .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ROSE)));
                if (marker != null) radarMarkers.add(marker);
            }
        }

        if (!cameraPositioned) {
            frameZone(center, radius);
            cameraPositioned = true;
        }
    }

    private void updateCircle(LatLng center, double radius) {
        if (zoneCircle == null) {
            zoneCircle = map.addCircle(new CircleOptions()
                    .center(center)
                    .radius(radius)
                    .strokeColor(0xff1a66f4)
                    .strokeWidth(2.5f * dp)
                    .fillColor(0x261a66f4));
        } else {
            zoneCircle.setCenter(center);
            zoneCircle.setRadius(radius);
        }
    }

    private void clearMatchMarkers() {
        if (missionMarker != null) missionMarker.setVisible(false);
        for (Marker marker : radarMarkers) marker.remove();
        radarMarkers.clear();
    }

    private void frameZone(LatLng center, double radiusMeters) {
        double padMeters = Math.max(radiusMeters * 1.35, 65.0);
        double dLat = padMeters / 111_320.0;
        double cosLat = Math.max(0.2, Math.cos(Math.toRadians(center.latitude)));
        double dLng = padMeters / (111_320.0 * cosLat);
        LatLngBounds bounds = new LatLngBounds(
                new LatLng(center.latitude - dLat, center.longitude - dLng),
                new LatLng(center.latitude + dLat, center.longitude + dLng));
        if (getWidth() > 0 && getHeight() > 0) {
            map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, Math.round(16 * dp)));
        } else {
            float zoom = radiusMeters <= 50 ? 18.2f : radiusMeters <= 75 ? 17.6f : 17.1f;
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(center, zoom));
        }
    }
}
