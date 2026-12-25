package com.camiyoca.app.ui;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Matrix;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.camiyoca.app.R;
import com.camiyoca.app.game.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Menempatkan anak pada koordinat desain 390 x 844. Skala layar diatur lewat density
 * (lihat ScreenHost), jadi 1dp di layout selalu sama dengan 1 satuan desain.
 */
public class DesignLayout extends ViewGroup {
    public static final int DESIGN_WIDTH = 390;
    public static final int DESIGN_HEIGHT = 844;

    private static final int ANCHOR_SELF = 1;
    private static final int ANCHOR_LIMIT = 2;

    private float offsetX;
    private float offsetY;
    private boolean frozen;

    public DesignLayout(Context context) {
        this(context, null);
    }

    public DesignLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClipChildren(false);
        setMotionEventSplittingEnabled(false);
    }

    /** Geseran isi terhadap tepi kiri dan atas layar, dalam piksel. */
    public void setOffset(float x, float y) {
        offsetX = x;
        offsetY = y;
        requestLayout();
    }

    public float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    public float toDesignX(float px) {
        return (px - offsetX) / dp(1);
    }

    public float toDesignY(float px) {
        return (px - offsetY) / dp(1);
    }

    /** Layar yang sedang pergi tidak boleh menerima sentuhan lagi. */
    void setFrozen(boolean frozen) {
        this.frozen = frozen;
        setImportantForAccessibility(frozen
                ? IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                : IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return frozen || super.onInterceptTouchEvent(event);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int height = MeasureSpec.getSize(heightSpec);
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            LayoutParams lp = (LayoutParams) child.getLayoutParams();
            int childWidth = lp.fillsWidth(dp(DESIGN_WIDTH)) && lp.bleeds() ? width : lp.width;
            int childHeight;
            if (lp.bleedBottom) childHeight = Math.max(0, height - Math.round(offsetY + lp.y));
            else if (lp.bleedTop) childHeight = Math.round(offsetY + lp.y) + lp.height;
            else childHeight = lp.height;
            child.measure(
                    MeasureSpec.makeMeasureSpec(Math.max(0, childWidth), MeasureSpec.EXACTLY),
                    childHeight >= 0
                            ? MeasureSpec.makeMeasureSpec(childHeight, MeasureSpec.EXACTLY)
                            : MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        }
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            LayoutParams lp = (LayoutParams) child.getLayoutParams();
            boolean full = lp.fillsWidth(dp(DESIGN_WIDTH)) && lp.bleeds();
            int left = full ? 0 : Math.round(offsetX + lp.x + lp.shiftX);
            int top = lp.bleedTop ? 0 : Math.round(offsetY + lp.y + lp.shiftY);
            child.layout(left, top, left + child.getMeasuredWidth(), top + child.getMeasuredHeight());
            if (full && child instanceof ImageView) cover((ImageView) child);
        }
    }

    /** Ilustrasi latar memenuhi lebar layar tanpa mengubah proporsi. Tepi bawahnya tetap di tempat. */
    private static void cover(ImageView image) {
        float width = image.getDrawable().getIntrinsicWidth();
        float height = image.getDrawable().getIntrinsicHeight();
        float scale = Math.max(image.getWidth() / width, image.getHeight() / height);
        Matrix matrix = new Matrix();
        matrix.setScale(scale, scale);
        matrix.postTranslate((image.getWidth() - width * scale) / 2, image.getHeight() - height * scale);
        image.setImageMatrix(matrix);
    }

    /** Mengisi teks, syarat tampil, dan avatar dari data terbaru. */
    public void bind(ScreenData data) {
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            LayoutParams lp = (LayoutParams) child.getLayoutParams();
            if (lp.bindText != null) ((TextView) child).setText(data.text(lp.bindText));
            if (lp.bindVisible != null) setVisible(child, data.flag(lp.bindVisible));
            if (lp.person >= 0) setPerson((ImageView) child, lp.person, data);
        }
    }

    public void setPerson(ImageView image, int player, ScreenData data) {
        int avatar = data.avatarOf(player);
        boolean pin = "revealed".equals(((LayoutParams) image.getLayoutParams()).group);
        image.setImageResource(pin ? Player.pin(avatar) : Player.avatar(avatar));
        String name = getResources().getString(Player.values()[player].label);
        image.setContentDescription(getResources().getString(R.string.fish_of, name));
    }

    /** Menukar tempat dua pemain di layar ini. */
    public void swapPersons(int first, int second, ScreenData data) {
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            LayoutParams lp = (LayoutParams) child.getLayoutParams();
            if (lp.person != first && lp.person != second) continue;
            lp.person = lp.person == first ? second : first;
            setPerson((ImageView) child, lp.person, data);
        }
    }

    public View findPerson(int player) {
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (((LayoutParams) child.getLayoutParams()).person == player) return child;
        }
        return null;
    }

    /** Menampilkan elemen showWhen yang memuat keadaan ini dan menyembunyikan sisanya. */
    public void showState(String state) {
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            String[] states = ((LayoutParams) child.getLayoutParams()).showWhen;
            if (states == null) continue;
            boolean match = false;
            for (String s : states) match |= s.equals(state);
            setVisible(child, match);
        }
    }

    public List<View> group(String name) {
        List<View> views = new ArrayList<>();
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (name.equals(((LayoutParams) child.getLayoutParams()).group)) views.add(child);
        }
        return views;
    }

    public void shiftGroup(String name, float dx, float dy) {
        for (View child : group(name)) shift(child, dx, dy);
    }

    /** Geser elemen yang mengikuti posisi pemain dan elemen yang mengikuti batas zona. */
    public void shiftAnchors(float selfX, float selfY, float limitX, float limitY) {
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            int anchor = ((LayoutParams) child.getLayoutParams()).anchor;
            if (anchor == ANCHOR_SELF) shift(child, selfX, selfY);
            else if (anchor == ANCHOR_LIMIT) shift(child, limitX, limitY);
        }
    }

    private void shift(View child, float dx, float dy) {
        LayoutParams lp = (LayoutParams) child.getLayoutParams();
        lp.shiftX = dp(dx);
        lp.shiftY = dp(dy);
        requestLayout();
    }

    /** Memindahkan elemen dengan satuan desain. */
    public void place(View child, float x, float y, float width, float height) {
        LayoutParams lp = (LayoutParams) child.getLayoutParams();
        lp.x = dp(x);
        lp.y = dp(y);
        lp.shiftX = 0;
        lp.shiftY = 0;
        lp.width = Math.round(dp(width));
        lp.height = Math.round(dp(height));
        child.requestLayout();
    }

    /** Menambah elemen dari kode pada koordinat desain. */
    public void addAt(View child, int index, float x, float y, float width, float height) {
        LayoutParams lp = generateDefaultLayoutParams();
        lp.x = dp(x);
        lp.y = dp(y);
        lp.width = Math.round(dp(width));
        if (height > 0) lp.height = Math.round(dp(height));
        addView(child, index, lp);
    }

    public float widthOf(View child) {
        return child.getLayoutParams().width / dp(1);
    }

    public float leftOf(View child) {
        return ((LayoutParams) child.getLayoutParams()).x / dp(1);
    }

    public float bottomOf(View child) {
        LayoutParams lp = (LayoutParams) child.getLayoutParams();
        return (lp.y + lp.height) / dp(1);
    }

    public void setChildWidth(View child, float width) {
        int px = Math.max(1, Math.round(dp(width)));
        if (child.getLayoutParams().width == px) return;
        child.getLayoutParams().width = px;
        child.requestLayout();
    }

    /** Titik tengah animasi dalam satuan desain, relatif terhadap elemen. */
    void setPivot(View child, float x, float y) {
        LayoutParams lp = (LayoutParams) child.getLayoutParams();
        child.setPivotX(dp(x) - lp.x);
        child.setPivotY(dp(y) - lp.y);
    }

    static void setVisible(View view, boolean visible) {
        view.setVisibility(visible ? VISIBLE : GONE);
    }

    @Override
    public LayoutParams generateLayoutParams(AttributeSet attrs) {
        return new LayoutParams(getContext(), attrs);
    }

    @Override
    protected LayoutParams generateLayoutParams(ViewGroup.LayoutParams p) {
        return new LayoutParams(p);
    }

    @Override
    protected LayoutParams generateDefaultLayoutParams() {
        return new LayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    @Override
    protected boolean checkLayoutParams(ViewGroup.LayoutParams p) {
        return p instanceof LayoutParams;
    }

    public static class LayoutParams extends ViewGroup.LayoutParams {
        float x, y, shiftX, shiftY;
        String bindText, bindVisible, group;
        String[] showWhen;
        int person = -1;
        int anchor;
        boolean bleedTop, bleedBottom;

        LayoutParams(@NonNull Context context, AttributeSet attrs) {
            super(context, attrs);
            TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.DesignLayout_Layout);
            x = a.getDimension(R.styleable.DesignLayout_Layout_layout_x, 0);
            y = a.getDimension(R.styleable.DesignLayout_Layout_layout_y, 0);
            bindText = a.getString(R.styleable.DesignLayout_Layout_bindText);
            bindVisible = a.getString(R.styleable.DesignLayout_Layout_bindVisible);
            group = a.getString(R.styleable.DesignLayout_Layout_group);
            person = a.getInt(R.styleable.DesignLayout_Layout_person, -1);
            anchor = a.getInt(R.styleable.DesignLayout_Layout_anchor, 0);
            bleedTop = a.getBoolean(R.styleable.DesignLayout_Layout_bleedTop, false);
            bleedBottom = a.getBoolean(R.styleable.DesignLayout_Layout_bleedBottom, false);
            String states = a.getString(R.styleable.DesignLayout_Layout_showWhen);
            if (states != null) showWhen = states.split(" ");
            a.recycle();
        }

        LayoutParams(ViewGroup.LayoutParams source) {
            super(source);
        }

        boolean bleeds() {
            return bleedTop || bleedBottom;
        }

        boolean fillsWidth(float designWidth) {
            return x <= 0 && width >= designWidth - 1;
        }
    }
}
