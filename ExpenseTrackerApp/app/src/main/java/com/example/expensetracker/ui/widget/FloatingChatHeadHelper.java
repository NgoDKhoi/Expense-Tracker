package com.example.expensetracker.ui.widget;

import android.content.SharedPreferences;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;
import android.view.animation.OvershootInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Enables Messenger Chat Head-style free dragging, edge snapping, WindowInsets-safe clamping,
 * and SharedPreferences position persistence for a floating bubble view inside a parent container.
 */
public class FloatingChatHeadHelper implements View.OnTouchListener {

    public static final String KEY_SNAP_RIGHT = "ai_chat_head_snap_right";
    public static final String KEY_Y_FRACTION = "ai_chat_head_y_fraction";
    public static final boolean DEFAULT_SNAP_RIGHT = true;
    public static final float DEFAULT_Y_FRACTION = 0.72f;

    private static final float EDGE_MARGIN_DP = 12f;
    private static final float DOCK_TOP_MARGIN_DP = 8f;
    private static final float PRESS_SCALE = 0.92f;
    private static final long PRESS_ANIM_MS = 80L;
    private static final long SNAP_ANIM_MS = 260L;
    private static final float SNAP_OVERSHOOT = 1.05f;
    private static final float DOCK_OVERSHOOT = 0.85f;

    private final View targetView;
    private final View parentContainer;
    @Nullable
    private final SharedPreferences prefs;
    private final float marginPx;
    private final float dockTopMarginPx;
    private final int touchSlop;

    private int leftInsetPx = 0;
    private int topInsetPx = 0;
    private int rightInsetPx = 0;
    private int bottomInsetPx = 0;
    private boolean isDocked = false;
    private boolean hasPositionedOnce = false;
    private int lastParentWidth = -1;
    private int lastParentHeight = -1;
    private int lastViewWidth = -1;
    private int lastViewHeight = -1;

    private float downRawX;
    private float downRawY;
    private float startViewX;
    private float startViewY;
    private boolean isDragging;

    public FloatingChatHeadHelper(@NonNull View targetView,
                                  @NonNull View parentContainer,
                                  @Nullable SharedPreferences prefs) {
        this.targetView = targetView;
        this.parentContainer = parentContainer;
        this.prefs = prefs;
        float density = targetView.getResources().getDisplayMetrics().density;
        this.marginPx = EDGE_MARGIN_DP * density;
        this.dockTopMarginPx = DOCK_TOP_MARGIN_DP * density;
        this.touchSlop = ViewConfiguration.get(targetView.getContext()).getScaledTouchSlop();
    }

    /**
     * Attaches touch and layout listeners so the bubble positions cleanly before the first draw
     * and stays inside safe bounds on orientation or system-bar changes.
     */
    public void attach() {
        targetView.setOnTouchListener(this);
        View.OnLayoutChangeListener layoutListener = (v, l, t, r, b, ol, ot, or, ob) -> {
            if (isDragging) {
                return;
            }
            int parentW = parentContainer.getWidth();
            int parentH = parentContainer.getHeight();
            int viewW = targetView.getWidth();
            int viewH = targetView.getHeight();
            if (parentW <= 0 || parentH <= 0 || viewW <= 0 || viewH <= 0) {
                return;
            }
            boolean sizeChanged = parentW != lastParentWidth
                    || parentH != lastParentHeight
                    || viewW != lastViewWidth
                    || viewH != lastViewHeight;
            if (!hasPositionedOnce || sizeChanged) {
                lastParentWidth = parentW;
                lastParentHeight = parentH;
                lastViewWidth = viewW;
                lastViewHeight = viewH;
                if (isDocked) {
                    applyDockedPosition(false);
                } else {
                    applySavedPosition(false);
                }
            }
        };
        parentContainer.addOnLayoutChangeListener(layoutListener);
        targetView.addOnLayoutChangeListener(layoutListener);
    }

    /**
     * Updates all system-bar insets and re-clamps/repositions the bubble if not actively dragged.
     */
    public void updateSystemBarInsets(int left, int top, int right, int bottom) {
        int normLeft = Math.max(0, left);
        int normTop = Math.max(0, top);
        int normRight = Math.max(0, right);
        int normBottom = Math.max(0, bottom);
        if (this.leftInsetPx == normLeft
                && this.topInsetPx == normTop
                && this.rightInsetPx == normRight
                && this.bottomInsetPx == normBottom) {
            return;
        }
        this.leftInsetPx = normLeft;
        this.topInsetPx = normTop;
        this.rightInsetPx = normRight;
        this.bottomInsetPx = normBottom;
        if (!isDragging && parentContainer.getWidth() > 0 && targetView.getWidth() > 0) {
            if (isDocked) {
                applyDockedPosition(false);
            } else {
                applySavedPosition(false);
            }
        }
    }

    /**
     * Updates the bottom system-bar inset and re-clamps the bubble if not actively dragged.
     */
    public void updateBottomInset(int bottomInsetPx) {
        updateSystemBarInsets(this.leftInsetPx, this.topInsetPx, this.rightInsetPx, bottomInsetPx);
    }

    public boolean isSnappedRight() {
        return prefs == null || prefs.getBoolean(KEY_SNAP_RIGHT, DEFAULT_SNAP_RIGHT);
    }

    public boolean isDocked() {
        return isDocked;
    }

    /**
     * Docks the chat head to the top left/right corner above the popup chat window, or undocks
     * it back to its persisted floating edge position.
     */
    public void setDocked(boolean docked, boolean animate) {
        if (this.isDocked == docked) {
            return;
        }
        this.isDocked = docked;
        this.isDragging = false;
        if (docked) {
            applyDockedPosition(animate);
        } else {
            applySavedPosition(animate);
        }
    }

    /**
     * Applies the top-docked position matching the current horizontal edge.
     */
    public void applyDockedPosition(boolean animate) {
        int parentW = parentContainer.getWidth();
        int parentH = parentContainer.getHeight();
        int viewW = targetView.getWidth();
        int viewH = targetView.getHeight();
        if (parentW <= 0 || parentH <= 0 || viewW <= 0 || viewH <= 0) {
            return;
        }

        float effLeft = Math.max(parentContainer.getPaddingLeft(), leftInsetPx);
        float effTop = Math.max(parentContainer.getPaddingTop(), topInsetPx);
        float effRight = Math.max(parentContainer.getPaddingRight(), rightInsetPx);

        float targetX = computeSnapX(isSnappedRight(), marginPx, viewW, parentW, effLeft, effRight);
        float targetY = computeDockTopY(effTop, dockTopMarginPx);

        targetView.animate().cancel();
        if (animate && hasPositionedOnce) {
            targetView.animate()
                    .x(targetX)
                    .y(targetY)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(SNAP_ANIM_MS)
                    .setInterpolator(new OvershootInterpolator(DOCK_OVERSHOOT))
                    .start();
        } else {
            targetView.setX(targetX);
            targetView.setY(targetY);
        }
        hasPositionedOnce = true;
    }

    /**
     * Applies the persisted edge & vertical ratio immediately or smoothly.
     */
    public void applySavedPosition(boolean animate) {
        int parentW = parentContainer.getWidth();
        int parentH = parentContainer.getHeight();
        int viewW = targetView.getWidth();
        int viewH = targetView.getHeight();
        if (parentW <= 0 || parentH <= 0 || viewW <= 0 || viewH <= 0) {
            return;
        }

        boolean snapRight = isSnappedRight();
        float yFraction = prefs != null ? prefs.getFloat(KEY_Y_FRACTION, DEFAULT_Y_FRACTION) : DEFAULT_Y_FRACTION;

        float effLeft = Math.max(parentContainer.getPaddingLeft(), leftInsetPx);
        float effTop = Math.max(parentContainer.getPaddingTop(), topInsetPx);
        float effRight = Math.max(parentContainer.getPaddingRight(), rightInsetPx);

        float minY = computeMinY(effTop, marginPx);
        float maxY = computeMaxY(parentH, bottomInsetPx, viewH, marginPx, minY);
        float targetX = computeSnapX(
                snapRight,
                marginPx,
                viewW,
                parentW,
                effLeft,
                effRight
        );
        float targetY = resolveYFromFraction(yFraction, minY, maxY);

        targetView.animate().cancel();
        if (animate && hasPositionedOnce) {
            targetView.animate()
                    .x(targetX)
                    .y(targetY)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(SNAP_ANIM_MS)
                    .setInterpolator(new OvershootInterpolator(SNAP_OVERSHOOT))
                    .start();
        } else {
            targetView.setX(targetX);
            targetView.setY(targetY);
        }
        hasPositionedOnce = true;
    }

    @Override
    public boolean onTouch(View v, MotionEvent event) {
        int parentW = parentContainer.getWidth();
        int parentH = parentContainer.getHeight();
        int viewW = v.getWidth();
        int viewH = v.getHeight();

        float effLeft = Math.max(parentContainer.getPaddingLeft(), leftInsetPx);
        float effTop = Math.max(parentContainer.getPaddingTop(), topInsetPx);
        float effRight = Math.max(parentContainer.getPaddingRight(), rightInsetPx);

        float minX = effLeft + marginPx;
        float maxX = Math.max(minX, parentW - effRight - viewW - marginPx);
        float minY = computeMinY(effTop, marginPx);
        float maxY = computeMaxY(parentH, bottomInsetPx, viewH, marginPx, minY);

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                v.animate().cancel();
                v.setAlpha(1f);
                downRawX = event.getRawX();
                downRawY = event.getRawY();
                startViewX = v.getX();
                startViewY = v.getY();
                isDragging = false;
                disallowParentIntercept(v, true);
                v.animate()
                        .scaleX(PRESS_SCALE)
                        .scaleY(PRESS_SCALE)
                        .setDuration(PRESS_ANIM_MS)
                        .start();
                return true;

            case MotionEvent.ACTION_MOVE:
                if (isDocked) {
                    return true;
                }
                float dx = event.getRawX() - downRawX;
                float dy = event.getRawY() - downRawY;
                if (!isDragging && (dx * dx + dy * dy) > (touchSlop * touchSlop)) {
                    isDragging = true;
                }
                if (isDragging) {
                    v.setX(clamp(startViewX + dx, minX, maxX));
                    v.setY(clamp(startViewY + dy, minY, maxY));
                }
                return true;

            case MotionEvent.ACTION_UP:
                disallowParentIntercept(v, false);
                if (isDocked || !isDragging) {
                    isDragging = false;
                    v.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(PRESS_ANIM_MS)
                            .start();
                    v.performClick();
                    return true;
                }
                isDragging = false;
                snapAndPersist(v, effLeft, effRight, minY, maxY);
                return true;

            case MotionEvent.ACTION_CANCEL:
                disallowParentIntercept(v, false);
                if (!isDocked && isDragging) {
                    isDragging = false;
                    snapAndPersist(v, effLeft, effRight, minY, maxY);
                } else {
                    isDragging = false;
                    v.animate().scaleX(1f).scaleY(1f).setDuration(PRESS_ANIM_MS).start();
                }
                return true;

            default:
                return false;
        }
    }

    private void snapAndPersist(@NonNull View v, float leftPad, float rightPad, float minY, float maxY) {
        int parentW = parentContainer.getWidth();
        int viewW = v.getWidth();
        boolean snapRight = shouldSnapRight(
                v.getX(),
                viewW,
                parentW,
                leftPad,
                rightPad
        );
        float targetX = computeSnapX(
                snapRight,
                marginPx,
                viewW,
                parentW,
                leftPad,
                rightPad
        );
        float targetY = clamp(v.getY(), minY, maxY);
        float yFraction = computeYFraction(targetY, minY, maxY);

        if (prefs != null) {
            prefs.edit()
                    .putBoolean(KEY_SNAP_RIGHT, snapRight)
                    .putFloat(KEY_Y_FRACTION, yFraction)
                    .apply();
        }

        hasPositionedOnce = true;
        v.animate()
                .x(targetX)
                .y(targetY)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(SNAP_ANIM_MS)
                .setInterpolator(new OvershootInterpolator(SNAP_OVERSHOOT))
                .start();
    }

    private static void disallowParentIntercept(@NonNull View v, boolean disallow) {
        ViewParent parent = v.getParent();
        if (parent != null) {
            parent.requestDisallowInterceptTouchEvent(disallow);
        }
    }

    public static float clamp(float value, float min, float max) {
        if (max < min) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    public static boolean shouldSnapRight(float viewX,
                                          float viewWidth,
                                          float parentWidth,
                                          float leftPadding,
                                          float rightPadding) {
        float viewCenterX = viewX + viewWidth * 0.5f;
        float safeWidth = Math.max(0f, parentWidth - leftPadding - rightPadding);
        float midX = leftPadding + safeWidth * 0.5f;
        return viewCenterX >= midX;
    }

    public static float computeSnapX(boolean snapRight,
                                     float marginPx,
                                     float viewWidth,
                                     float parentWidth,
                                     float leftPadding,
                                     float rightPadding) {
        float minX = leftPadding + marginPx;
        float maxX = parentWidth - rightPadding - viewWidth - marginPx;
        if (maxX < minX) {
            return minX;
        }
        return snapRight ? maxX : minX;
    }

    public static float computeMinY(float topPadding, float marginPx) {
        return topPadding + marginPx;
    }

    public static float computeMaxY(float parentHeight,
                                    float bottomInsetPx,
                                    float viewHeight,
                                    float marginPx,
                                    float minY) {
        float maxY = parentHeight - bottomInsetPx - viewHeight - marginPx;
        return Math.max(minY, maxY);
    }

    public static float computeYFraction(float viewY, float minY, float maxY) {
        float range = maxY - minY;
        if (range <= 0f) {
            return 0f;
        }
        return clamp((viewY - minY) / range, 0f, 1f);
    }

    public static float resolveYFromFraction(float yFraction, float minY, float maxY) {
        float clampedFraction = clamp(yFraction, 0f, 1f);
        return minY + clampedFraction * Math.max(0f, maxY - minY);
    }

    public static float computeDockTopY(float topInsetPx, float dockTopMarginPx) {
        return Math.max(0f, topInsetPx) + Math.max(0f, dockTopMarginPx);
    }

    /**
     * Shows the global chat head only when no non-AI overlay fragment or onboarding dialog is active.
     */
    public static boolean shouldShowChatHead(int backStackEntryCount, boolean hasOnboardingDialog) {
        return shouldShowChatHead(backStackEntryCount, hasOnboardingDialog, false);
    }

    /**
     * Keeps the chat head visible and docked when only the AI assistant popup is expanded,
     * while hiding it whenever any other overlay or onboarding dialog covers the screen.
     */
    public static boolean shouldShowChatHead(int backStackEntryCount,
                                             boolean hasOnboardingDialog,
                                             boolean isAiChatExpanded) {
        if (hasOnboardingDialog) {
            return false;
        }
        if (isAiChatExpanded) {
            return backStackEntryCount <= 1;
        }
        return backStackEntryCount == 0;
    }
}
