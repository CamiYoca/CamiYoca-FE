package com.camiyoca.app.live;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.location.Location;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

/** North-up, in metres. The server supplies only pins the viewer may see. */
final class LiveArena extends View {
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp = getResources().getDisplayMetrics().density;
    private JSONObject zone, mission;
    private JSONArray radar;
    private Location position;
    private float scale;

    LiveArena(Context context) {
        super(context);
        brush.setTextAlign(Paint.Align.CENTER);
        brush.setTextSize(13 * dp);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void update(JSONObject game, Location position) {
        zone = game.optJSONObject("zone");
        radar = game.optJSONArray("radar");
        mission = game.optJSONObject("mission");
        this.position = position;
        invalidate();
    }

    static Location point(JSONObject json) {
        Location point = new Location("arena");
        point.setLatitude(json.optDouble("lat"));
        point.setLongitude(json.optDouble("lng"));
        return point;
    }

    static String direction(Location from, JSONObject to) {
        if (from == null) return "Menunggu GPS";
        Location destination = point(to);
        int metres = Math.round(from.distanceTo(destination));
        String[] compass = {"utara", "timur laut", "timur", "tenggara", "selatan",
                "barat daya", "barat", "barat laut"};
        int heading = Math.round(from.bearingTo(destination) / 45);
        return metres == 0 ? "di sini" : metres + " m ke " + compass[(heading + 8) % 8];
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (zone == null) return;
        float radius = (float) zone.optDouble("radius");
        float width = getWidth(), height = getHeight();
        float limit = Math.min(width, height) / 2 - 19 * dp;
        Location centre = point(zone);
        float range = position == null ? radius : Math.max(radius, centre.distanceTo(position));
        scale = limit / range;
        canvas.translate(width / 2, height / 2);
        brush.setStyle(Paint.Style.FILL);
        brush.setColor(0xffe9f4ff);
        canvas.drawCircle(0, 0, radius * scale, brush);
        brush.setStyle(Paint.Style.STROKE);
        brush.setStrokeWidth(2 * dp);
        brush.setColor(0xff1a66f4);
        canvas.drawCircle(0, 0, radius * scale, brush);
        brush.setColor(0xffaac9ec);
        brush.setStrokeWidth(dp);
        canvas.drawCircle(0, 0, radius * scale / 2, brush);
        canvas.drawLine(-limit, 0, limit, 0, brush);
        canvas.drawLine(0, -limit, 0, limit, brush);
        brush.setStyle(Paint.Style.FILL);
        brush.setColor(0xff142344);
        canvas.drawText("U", 0, -limit - 4 * dp, brush);
        if (mission != null) pin(canvas, centre, point(mission), 0xff087451, "M");
        if (radar != null) {
            for (int i = 0; i < radar.length(); i++) {
                pin(canvas, centre, point(radar.optJSONObject(i)), 0xffbe1943, String.valueOf(i + 1));
            }
        }
        if (position != null) pin(canvas, centre, position, 0xff1757e2, "•");
    }

    private void pin(Canvas canvas, Location centre, Location at, int colour, String label) {
        float distance = centre.distanceTo(at) * scale;
        double bearing = Math.toRadians(centre.bearingTo(at));
        float x = distance * (float) Math.sin(bearing);
        float y = -distance * (float) Math.cos(bearing);
        brush.setColor(0xffffffff);
        canvas.drawCircle(x, y, 12 * dp, brush);
        brush.setColor(colour);
        canvas.drawCircle(x, y, 10 * dp, brush);
        brush.setColor(0xffffffff);
        canvas.drawText(label, x, y + 4 * dp, brush);
    }
}
