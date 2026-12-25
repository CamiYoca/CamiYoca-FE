package com.camiyoca.app.game;

/** Lingkaran arena pada bidang peta 390 x 844. */
public final class Zone {
    public static final int DEFAULT_CENTER_X = 195;
    public static final int DEFAULT_CENTER_Y = 389;
    public static final int MIN_X = 164, MAX_X = 226, MIN_Y = 375, MAX_Y = 403;

    /** Tahap ukuran zona dalam persen dari radius awal. */
    public static final int FULL = 100, SHRUNK = 80, FINAL = 60, ROYALE = 58;

    private int meters = 100;
    private int centerX = DEFAULT_CENTER_X;
    private int centerY = DEFAULT_CENTER_Y;

    public int meters() {
        return meters;
    }

    public void setMeters(int meters) {
        if (meters != 50 && meters != 75 && meters != 100) {
            throw new IllegalArgumentException("Radius harus 50, 75, atau 100 meter");
        }
        this.meters = meters;
    }

    public int centerX() {
        return centerX;
    }

    public int centerY() {
        return centerY;
    }

    /** Titik tengah dibatasi supaya seluruh zona tetap terlihat di peta. */
    public void moveCenter(float x, float y) {
        centerX = Math.round(Math.max(MIN_X, Math.min(MAX_X, x)));
        centerY = Math.round(Math.max(MIN_Y, Math.min(MAX_Y, y)));
    }

    public int radius(int stage) {
        switch (stage) {
            case FULL:
                return pick(74, 111, 148);
            case SHRUNK:
                return pick(59, 89, 118);
            case FINAL:
                return pick(44, 67, 89);
            case ROYALE:
                return pick(43, 64, 86);
            default:
                throw new IllegalArgumentException("Tahap zona tidak dikenal: " + stage);
        }
    }

    public Circle circle(int stage) {
        int shift = stage == ROYALE ? 12 : 0;
        int r = radius(stage);
        return new Circle(centerX + shift, centerY + shift, r);
    }

    private int pick(int at50, int at75, int at100) {
        return meters == 50 ? at50 : meters == 75 ? at75 : at100;
    }

    /** Lingkaran dengan pusat dan radius dalam satuan desain. */
    public static final class Circle {
        public final float x, y, radius;

        public Circle(float x, float y, float radius) {
            this.x = x;
            this.y = y;
            this.radius = radius;
        }

        public float bottom() {
            return y + radius;
        }

        public Circle towards(Circle target, float progress) {
            return new Circle(
                    x + (target.x - x) * progress,
                    y + (target.y - y) * progress,
                    radius + (target.radius - radius) * progress);
        }

        public boolean sameAs(Circle other) {
            return x == other.x && y == other.y && radius == other.radius;
        }
    }
}
