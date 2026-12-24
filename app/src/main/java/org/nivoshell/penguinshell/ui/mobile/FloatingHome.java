// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.Display;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;
import android.view.animation.AnimationUtils;
import android.widget.Button;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/** One gesture surface. Each world retains its own positions when switching. */
public final class FloatingHome extends View implements SensorEventListener {
    public interface Listener {
        void onTap(String id);
        void onHold(String id, float xPx, float yPx);
        default void onBackgroundSwipe(BackgroundSwipe action) { }
        /** The first app in sight of the drawer while it scrolls. */
        default void onDrawerAt(String id) { }
        /** How far the drawer is open, from 0 to 1, while it moves. */
        default void onReveal(float open) { }
        /** The user has placed the icons of Home by hand, in this order. */
        default void onOrder(java.util.List<String> ids) { }
    }

    // Outside the package[/activity][@profile] namespace. A widget is a
    // physics body, never an app that can be launched, hidden or uninstalled.
    public static final String WIDGET_PREFIX = "@widget/";
    public static final String GROUP_PREFIX = "@group/";
    private static final int NONE = -1;
    // The press, the pick-up and the landing share this spring.
    private static final int SETTLE_MS = 420;
    private static final float RAD_TO_DEG = 57.29578f;
    private final Listener listener;
    private final SensorManager sensors;
    private final AccessibilityManager accessibility;
    private final Flow home = new Flow(), drawer = new Flow();
    private Flow flow = home;
    private final TiltInput tilt = new TiltInput();
    private final ArrayList<String> ids = new ArrayList<>();
    private final ArrayList<Bitmap> images = new ArrayList<>();
    private boolean[] upright = new boolean[0];
    private final ArrayList<Flow.Item> items = new ArrayList<>();
    private final ArrayList<Flow.Item> departing = new ArrayList<>();
    private final ArrayList<Bitmap> oldImages = new ArrayList<>();
    // Cache the shared identity once per navigation, never by hashing 500
    // package names on each animation frame.
    private final ArrayList<Flow.Item> origins = new ArrayList<>();
    private final MotionLight light;
    private final ThrowVelocity throwVelocity = new ThrowVelocity();
    private boolean collisionHaptics, motionLight = true;
    private int accent;
    private final CollisionFeedback contacts = new CollisionFeedback();
    private final ImpactBuzz buzz;
    private final MobilePacing pacing = new MobilePacing();
    private Flow previous;
    // Virtual children already have stable indices. Do not retain a second
    // hash table of the same package names for accessibility.
    private String[] labels = new String[0];
    private int diameterDp = -1, shakePercent = -1;
    private final float dp;
    private final int slop, longPress;
    private final RectF rect = new RectF();
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final DrawerReveal reveal = new DrawerReveal();

    private int pressed = NONE, finger = NONE, keyboard = NONE;
    private int selected = NONE, hovered = NONE;
    private float downX, downY, startX, startY;
    private float swipeOriginX = .5f, swipeOriginY = .88f;
    private boolean drawerSwipe;
    private static final int OPEN_DRAWER = 0x01020000;
    private static final int OPEN_SEARCH = 0x01020001;
    private static final int OPEN_NOTIFICATIONS = 0x01020002;
    private long downAt, lastTouch, dragAt, releasedAt;
    // Tiny icons have larger tap targets. A stroke in their transparent margin
    // must still navigate, even in a very dense app drawer.
    private int nearby = NONE;
    private boolean emptyPress, holdBackground;
    private long tappedAt = Long.MIN_VALUE / 2;
    private float tappedX, tappedY;
    private boolean haptics = true, hasSensor, gravityEnabled;
    private int released = NONE;
    private float fromScale, releaseScale = 1;
    private VelocityTracker tracker;
    private boolean dragging, motionEnabled = true, saving;
    private boolean usesSensor = true, physics = true, placed;
    private boolean attached, paused, running, subscribed, pendingFrame, explore;
    // Finger on the background: hold to gather the icons, let go to scatter them.
    private static final int GATHER_MS = 280;
    private static final int GATHER_LIMIT = 120, LINK_LIMIT = 80, SHADOW_LIMIT = 80;
    private static final float PULL_REACH = 250;
    private boolean tapWave, magnet, gathering, smooth, links, steadyPace, askedFast, squeezed;
    private int formation;
    private float softness, holdX, holdY;
    private long gatherAt;
    private boolean shadow, calm;
    // One finger moves the stream of the drawer.
    private boolean streaming, atTop;
    // The drawer comes and goes with the finger, and can be caught again on its way.
    private static final float PAGE_TRAVEL = 250;
    private boolean mayOpen, mayClose, leading, leadDown, leadMoved, letGo, forward, returning;
    private float leadFrom, leadBase, leadSpeed, openness = -1;
    private long returnedAt;
    // A stroke on the background takes the whole scene along for a few dp.
    private float leanX, leanY, leanVx, leanVy;
    // Last position and smoothed speed of that stroke, in dp and dp/s.
    private float strokeX, strokeY, strokeVx, strokeVy;
    private long strokeAt;
    private long leaned;
    private int nudges;
    private float streamY;
    private long streamed;
    private VelocityTracker flick;
    private String front;
    private int soughtTick;
    private String asked = "";
    private int drawerInset;
    private java.util.Set<String> spotlight;
    private long spotAt;
    private static final int SHADOW_EDGE = 96;
    private static Bitmap shade;
    private final Sparks sparks = new Sparks();
    private final Paint thread = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Links bonds;
    private final TextPaint nameInk = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint namePlate = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int named = NONE;
    private String name = "";
    private float nameWidth;
    private long namedAt;
    // The icon that opened an app greets the user on the way back.
    private String launched;
    private long launchedAt, vsync;
    private Choreographer choreographer;
    private long lastFrame, activeUntil, since, nextDisplayCheck;
    private double seconds;
    private final AccessibilityManager.TouchExplorationStateChangeListener exploration =
            enabled -> { cancelPress(); clearVirtualFocus(); keyboard = NONE; refresh(); };

    public FloatingHome(Context c, Listener listener) {
        super(c);
        this.listener = listener;
        sensors = c.getSystemService(SensorManager.class);
        accessibility = c.getSystemService(AccessibilityManager.class);
        dp = getResources().getDisplayMetrics().density;
        light = new MotionLight(dp);
        bonds = new Links(dp);
        buzz = new ImpactBuzz(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        longPress = Math.max(490, ViewConfiguration.getLongPressTimeout());
        setFocusable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeWidth(2 * dp);
        thread.setStrokeCap(Paint.Cap.ROUND);
        nameInk.setColor(0xfff3f7fc);
        nameInk.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        nameInk.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14, getResources().getDisplayMetrics()));
    }

    private static Bitmap bitmap(Drawable icon) {
        return icon instanceof BitmapDrawable ? ((BitmapDrawable)icon).getBitmap() : null;
    }

    /** Package changes update the scene. Incremental bitmap loads only refresh the artwork. */
    public void setApps(LinkedHashMap<String,Drawable> entries, boolean expanded) {
        Flow next = expanded ? drawer : home;
        boolean switchPage = next != flow, silent = switchPage && returning;
        // A new reading or icon batch often changes just one texture. Match
        // in insertion order without rehashing or copying the whole drawer.
        // On a mismatch this page is rebuilt below. A page switch always
        // bypasses this pass to preserve its outgoing artwork for the fade.
        if (!switchPage && entries.size() == ids.size()) {
            int i = 0;
            boolean repaint = false;
            for (Map.Entry<String,Drawable> entry : entries.entrySet()) {
                if (!ids.get(i).equals(entry.getKey())) break;
                Bitmap image = bitmap(entry.getValue());
                if (images.get(i) != image) {
                    images.set(i, image);
                    repaint = true;
                }
                ++i;
            }
            if (i == ids.size()) {
                if (repaint) invalidate();
                return;
            }
        }
        cancelPress();
        clearVirtualFocus();
        keyboard = NONE;
        released = NONE;
        light.clear();
        endTransition();
        if (switchPage) {
            next.sync(new ArrayList<>(entries.keySet()));
            if (next == drawer && !silent) next.settle();
        }
        if (switchPage && !silent && running && motionEnabled && !explore) {
            previous = flow;
            for (int i = 0; i < ids.size(); ++i) {
                // An icon whose other place is far down the drawer fades here instead of flying there.
                if (inSight(flow, ids.get(i)) && !(entries.containsKey(ids.get(i)) && inSight(next, ids.get(i)))) {
                    departing.add(items.get(i));
                    oldImages.add(images.get(i));
                }
            }
        }
        flow = next;
        if (switchPage) flow.rebaseTilt(tilt.tx, tilt.ty);
        boolean fresh = ids.isEmpty();
        ids.clear();
        for (String id : entries.keySet()) ids.add(id);
        if (labels.length < ids.size()) labels = new String[ids.size()];
        else java.util.Arrays.fill(labels, null);
        flow.sync(ids);
        items.clear();
        front = null;
        spotlight = null;
        if (upright.length < ids.size()) upright = new boolean[ids.size()];
        for (int i = 0; i < ids.size(); ++i) {
            String id = ids.get(i);
            items.add(flow.get(id));
            upright[i] = id.startsWith(WIDGET_PREFIX) || id.startsWith(GROUP_PREFIX);
            // A favourite or widget added in front of the user grows into place.
            Flow.Item item = items.get(i);
            if (item.born == 0) item.born = subscribed && !switchPage && (!expanded || calm) && !fresh
                    ? SystemClock.uptimeMillis() : 1;
        }
        if (previous != null) {
            for (String id : ids) origins.add(inSight(previous, id) && inSight(flow, id) ? previous.get(id) : null);
            Flow.Item trigger = home.get("drawer");
            long now = SystemClock.uptimeMillis();
            if (trigger != null && !drawerSwipe) reveal.start(trigger, expanded, now);
            else reveal.startAt(swipeOriginX * getWidth() / dp, swipeOriginY * getHeight() / dp, expanded, now);
            if (!expanded) drawerSwipe = false;
            if (leading) reveal.hold(0);
            else if (letGo) reveal.release(leadSpeed, forward, now);
            letGo = false;
        }
        wake(490);
        images.clear();
        for (Drawable icon : entries.values()) images.add(bitmap(icon));
        refresh();
        invalidate();
    }

    /**
     * Replace only the artwork of an existing body. The caller keeps its slot
     * only for the lifetime of one ordered page. Check the ID too, so a late
     * result can never paint an app at a reused index after a filter change.
     */
    public void updateImage(int slot, String id, Drawable icon) {
        if (!valid(slot) || !id.equals(ids.get(slot))) return;
        Bitmap image = bitmap(icon);
        if (image != null && images.get(slot) != image) {
            images.set(slot, image);
            invalidate();
        }
    }

    /** Home never hides an icon. The drawer does, above and below the screen. */
    private boolean inSight(Flow world, String id) {
        if (!world.isRiver()) return world.get(id) != null;
        Flow.Item item = world.get(id);
        return item != null && item.y > -item.size * .5f && item.y < getHeight() / dp + item.size * .5f;
    }

    private void endTransition() {
        reveal.end();
        returning = false;
        previous = null;
        origins.clear();
        departing.clear();
        oldImages.clear();
    }

    public void setInteraction(int intensity, boolean haptic) {
        home.setIntensity(intensity * .01f);
        drawer.setIntensity(intensity * .01f);
        haptics = haptic;
    }

    /** The default: one soft rebound for everything, no spin and short openings. */
    public void setCalm(boolean enabled) {
        if (calm == enabled) return;
        calm = enabled;
        reveal.calm = enabled;
        home.setCalm(enabled);
        drawer.setCalm(enabled);
        orderDrawer();
        invalidate();
    }

    /** The drawer is one stream of live icons. Only the lively style with gravity piles them up. */
    private void orderDrawer() {
        boolean pile = gravityEnabled && !calm && physics;
        drawer.setGravity(pile);
        drawer.setSize(pile ? diameterDp : Math.min(diameterDp, 60));
        drawer.setRiver(!pile);
    }

    /** Off: every icon waits in its place, only the finger moves it and the phone may shake freely.
     * On again: each one returns to where it was. */
    public void setPhysics(boolean enabled) {
        if (physics == enabled) return;
        cancelGesture();
        physics = enabled;
        light.clear();
        sparks.clear();
        contacts.reset();
        leanX = leanY = leanVx = leanVy = 0;
        home.setPhysics(enabled);
        drawer.setPhysics(enabled);
        orderDrawer();
        if (chooseSensor()) {
            stopSensors();
            refresh();
        }
        wake(700);
        invalidate();
    }

    /** Smaller icons and closer rows in the drawer while a keyboard covers half of the screen. */
    public void setDrawerDense(boolean dense) {
        drawer.setDense(dense);
        if (flow != drawer) return;
        wake(700);
        invalidate();
    }

    /** Only the icons that answer to the phone need the accelerometer. True if that has changed. */
    private boolean chooseSensor() {
        boolean before = usesSensor;
        usesSensor = physics && (gravityEnabled || shakePercent > 0);
        return before != usesSensor;
    }

    /** The results of another search start at the first row. */
    public void setDrawerQuery(String query) {
        if (query.equals(asked)) return;
        asked = query;
        drawer.rewind();
    }

    /** Travel to an app of the drawer. Each request has its own number. */
    public void seekDrawer(int tick, String id) {
        if (soughtTick == tick) return;
        soughtTick = tick;
        drawer.seek(id, true);
        wake(300);
        invalidate();
    }

    /** 0 keeps the icons rigid. At 100 a cornered icon loses over a third of its width. */
    public void setElasticity(int percent) {
        float value = Math.max(0, Math.min(100, percent)) * .01f;
        if (softness == value) return;
        softness = value;
        home.setSoftness(value);
        drawer.setSoftness(value);
        invalidate();
    }

    /** One of Flow.FREE, ORDER or ORBIT. Gravity always wins over an arrangement. */
    public void setFormation(int formation) {
        if (gravityEnabled) formation = Flow.FREE;
        if (this.formation == formation) return;
        this.formation = formation;
        home.setFormation(formation);
        orderDrawer();
        wake(400);
    }

    /** A tap on the background pushes the icons around it. */
    public void setTapWave(boolean enabled) { tapWave = enabled; }

    /** Holding the background gathers the icons. Letting go scatters them. */
    public void setMagnet(boolean enabled) {
        if (magnet == enabled) return;
        magnet = enabled;
        if (!enabled) stopGathering();
    }

    /** Whether a finger may carry the drawer in from Home and out from its first row. */
    public void setPageDrag(boolean open, boolean close) {
        mayOpen = open;
        mayClose = close;
    }

    /** Bring every icon of Home within reach of the thumb, or let them all go again. */
    public void setReach(boolean near) {
        if (!home.setCeiling(near ? .46f : 0) || !subscribed) return;
        feel(HapticFeedbackConstants.GESTURE_START, HapticFeedbackConstants.CLOCK_TICK);
        wake(900);
        invalidate();
    }

    /** A sheet has just left. The icons behind it feel the air. Each time has its own number. */
    public void nudge(int count) {
        if (nudges == count) return;
        nudges = count;
        if (!physics || !subscribed || !tapWave || flow != home) return;
        flow.wave(getWidth() * .5f / dp, getHeight() * .5f / dp, calm ? 130 : 200);
        wake(700);
        invalidate();
    }

    /** A soft shadow under every icon, drawn from one small shared texture. */
    public void setShadow(boolean enabled) {
        if (shadow == enabled) return;
        shadow = enabled;
        invalidate();
    }

    /** Room at the right of the drawer for the letters, in dp. Home keeps the full width. */
    public void setDrawerInset(int dps) {
        if (drawerInset == dps) return;
        drawerInset = dps;
        if (getWidth() > 0 && getHeight() > 0) drawer.resize(Math.max(1, getWidth() / dp - dps), getHeight() / dp);
        wake(320);
        invalidate();
    }

    /** Dim every icon outside this set. Null lights them all again. */
    public void setSpotlight(java.util.Set<String> lit) {
        if (java.util.Objects.equals(spotlight, lit)) return;
        spotlight = lit;
        spotAt = SystemClock.uptimeMillis();
        wake(260);
        invalidate();
    }

    /** Connections between nearby favourites and, while it pulls, with the magnet. See Links for the looks. */
    public void setLinks(boolean enabled, int style) {
        links = enabled;
        bonds.setStyle(style);
        invalidate();
    }

    /** Follow a 90 or 120 Hz screen while something moves fast. */
    public void setSmooth(boolean enabled) {
        if (smooth == enabled) return;
        smooth = enabled;
        nextDisplayCheck = 0;
        if (!enabled) requestPace(false);
    }

    private void requestPace(boolean fast) {
        if (askedFast == fast) return;
        askedFast = fast;
        if (Build.VERSION.SDK_INT >= 35) setRequestedFrameRate(fast
                ? REQUESTED_FRAME_RATE_CATEGORY_HIGH : REQUESTED_FRAME_RATE_CATEGORY_DEFAULT);
    }

    private void configurePace(long now) {
        Display display = getDisplay();
        pacing.configure(display == null ? 60 : display.getRefreshRate(), saving, smooth, now);
        nextDisplayCheck = now + 1000;
    }

    private void stopFrames() {
        if (pendingFrame && choreographer != null) choreographer.removeFrameCallback(frame);
        pendingFrame = false;
    }

    private boolean reachesTop;
    private float[] topObstaclesPx;

    /** Insets are pixels. Both worlds integrate positions and velocities in dp. */
    public void setTopEdge(boolean edgeToEdge, float[] cutoutsPx) {
        if (!edgeToEdge || (cutoutsPx != null && cutoutsPx.length == 0)) cutoutsPx = null;
        if (reachesTop == edgeToEdge && java.util.Arrays.equals(topObstaclesPx, cutoutsPx)) return;
        reachesTop = edgeToEdge;
        topObstaclesPx = cutoutsPx == null ? null : cutoutsPx.clone();
        float[] localDp = topObstaclesPx == null ? null : topObstaclesPx.clone();
        if (localDp != null) {
            for (int i = 0; i < localDp.length; i++) localDp[i] /= dp;
        }
        home.setTopEdge(edgeToEdge, localDp);
        drawer.setTopEdge(edgeToEdge, localDp);
        lastFrame = 0;
        wake(320);
        if (running) invalidate();
    }

    public void setMotionLight(boolean enabled) {
        if (motionLight == enabled) return;
        motionLight = enabled;
        if (!enabled) light.clear();
        invalidate();
    }

    private boolean lighting() {
        return motionLight && physics && subscribed && !saving && !explore && keyboard == NONE && selected == NONE;
    }

    public void setCollisionFeedback(boolean enabled) {
        if (enabled == collisionHaptics) return;
        collisionHaptics = enabled;
        contacts.reset();
        flow.consumeImpact();
    }

    public void setLabels(Map<String,String> names) {
        boolean changed = false;
        for (int i = 0; i < ids.size(); ++i) {
            String name = names.get(ids.get(i));
            if (!java.util.Objects.equals(name, labels[i])) {
                labels[i] = name;
                changed = true;
            }
        }
        if (changed) sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
    }

    public void configure(int diameter, boolean gravity, boolean motion, boolean economy,
                          int accent, int shakeSensitivity) {
        // Compose also calls update for label-only and unrelated UI changes.
        // Keep a sleeping pile asleep unless its presentation really changed.
        if (diameterDp == diameter && gravityEnabled == gravity && motionEnabled == motion &&
                saving == economy && this.accent == accent && shakePercent == shakeSensitivity) return;
        diameterDp = diameter;
        shakePercent = shakeSensitivity;
        if (this.accent != accent) {
            this.accent = accent;
            line.setColor(accent);
            thread.setColor(accent);
            light.tint(accent);
            bonds.tint(accent);
        }
        home.setSize(diameter);
        gravityEnabled = gravity;
        home.setGravity(gravity);
        orderDrawer();
        // Flotation without shakes requires the frame clock but no accelerometer.
        boolean sensorChange = chooseSensor();
        tilt.setSensitivity(shakeSensitivity);
        if (sensorChange || motionEnabled != motion || saving != economy) {
            if (!motion) cancelPress();
            motionEnabled = motion;
            saving = economy;
            if (saving) light.clear();
            if (sensorChange) {
                stopSensors();
            } else if (subscribed && motion) {
                // A rate change is not a new gesture or a new orientation.
                unsubscribe();
            }
            refresh();
        }
        invalidate();
    }

    public void setPaused(boolean value) {
        if (paused == value) return;
        paused = value;
        refresh();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        // The bar and the keyboard take their place under the drawer while a finger may still be moving it.
        boolean turned = width != oldWidth, below = !turned && (leading || flow == drawer);
        if (!below) {
            cancelGesture();
            light.clear();
        }
        if (width > 0 && height > 0) {
            // Home is out of sight then. Squeezing it into what is left would scramble it.
            if (turned || flow == home) home.resize(width / dp, height / dp);
            drawer.resize(Math.max(1, width / dp - drawerInset), height / dp);
        }
        // Opening search may resize the canvas. Only a change of width
        // invalidates the transition origin.
        if (previous == null || turned || oldHeight <= 0) endTransition();
        else reveal.y *= height / (float) oldHeight;
        refresh();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        if (accessibility != null) accessibility.addTouchExplorationStateChangeListener(exploration);
        refresh();
    }

    @Override protected void onDetachedFromWindow() {
        attached = false;
        if (accessibility != null) accessibility.removeTouchExplorationStateChangeListener(exploration);
        refresh();
        super.onDetachedFromWindow();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        refresh();
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (attached) refresh();
    }

    private boolean talkBack() {
        return accessibility != null && accessibility.isTouchExplorationEnabled();
    }

    /** For tests without a focused window. */
    boolean assumeShown;

    private void refresh() {
        explore = talkBack();
        running = (assumeShown || attached && isShown() && hasWindowFocus() && getWindowVisibility() == VISIBLE)
                && getWidth() > 0 && getHeight() > 0 && !paused && !ids.isEmpty();
        if (!running) {
            keepOrder.run();
            cancelGesture();
            keyboard = NONE;
            clearVirtualFocus();
            stopFrames();
        }
        if (!running || !motionEnabled || explore) {
            endTransition();
            light.clear();
            contacts.reset();
            flow.consumeImpact();
            released = NONE;
            stopFrames();
            sparks.clear();
            requestPace(false);
            lastFrame = 0;
            stopSensors();
        } else if (!subscribed) {
            subscribed = true;
            configurePace(SystemClock.uptimeMillis());
            greet();
            since = SystemClock.elapsedRealtimeNanos();
            try {
                Sensor sensor = !usesSensor || sensors == null ? null :
                        sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
                hasSensor = sensor != null && sensors.registerListener(this, sensor, pacing.sensorMicros);
            } catch (RuntimeException unavailable) {
                // Inertial gestures and drifting also work on devices without sensors.
            }
        }
        if (running) invalidate();
    }

    /** Coming back from an app: its icon wobbles and nudges the ones around it. */
    private void greet() {
        String id = launched;
        launched = null;
        if (id == null || SystemClock.uptimeMillis() - launchedAt < 350) return;
        Flow.Item item = flow.get(id);
        if (item == null || !ids.contains(id)) return;
        flow.wobble(id, calm ? .7f : .9f);
        flow.wave(item.x, item.y, calm ? 90 : 130);
        wake(900);
    }

    private void unsubscribe() {
        subscribed = false;
        if (hasSensor && sensors != null) sensors.unregisterListener(this);
        hasSensor = false;
    }

    private void stopSensors() {
        if (!subscribed) return;
        unsubscribe();
        // Preserve the last projection until the first real sensor reading.
        // A synthetic flat frame would wake every disc on resume.
        float x = tilt.tx, y = tilt.ty;
        tilt.reset();
        tilt.tx = x;
        tilt.ty = y;
    }

    @Override public void onAccuracyChanged(Sensor unused, int ignored) { }

    @Override public void onSensorChanged(SensorEvent event) {
        if (!hasSensor || !subscribed || !running || event.timestamp < since || event.values.length < 3) return;
        Display display = getDisplay();
        int rotation = display == null ? Surface.ROTATION_0 : display.getRotation();
        tilt.sample(event.timestamp,rotation,event.values[0],event.values[1],event.values[2]);
        if (tilt.rebased) flow.rebaseTilt(tilt.tx,tilt.ty);
        if (keyboard != NONE || pressed != NONE || selected != NONE || streaming || leading) return;
        if (tilt.pushX != 0 || tilt.pushY != 0) flow.push(tilt.pushX, tilt.pushY);
        if (tilt.kickNormal > 0) {
            flow.kickNormal(tilt.kickNormal);
            shaken();
        } else if (tilt.kickX != 0 || tilt.kickY != 0) {
            flow.kick(tilt.kickX,tilt.kickY);
            shaken();
        } else if (gravityEnabled && (flow.isSleeping() ? !flow.sameSlope(tilt.tx, tilt.ty) : tilt.active)) {
            // In float mode, slow turns have no physical effect. They should
            // not keep the renderer at its interaction rate either.
            wake(220);
        }
    }

    private void shaken() {
        if (collisionHaptics && haptics) contacts.shaken(SystemClock.uptimeMillis());
        wake(420);
    }

    private void wake(long duration) {
        long now = SystemClock.uptimeMillis();
        if (now >= activeUntil) {
            stopFrames();
            invalidate();
        }
        activeUntil = Math.max(activeUntil,now + duration);
    }

    private final Choreographer.FrameCallback frame = nanos -> {
        pendingFrame = false;
        vsync = nanos;
        if (running) invalidate();
    };

    /** Time of the display period being drawn. The clock at the moment of drawing
     * jitters by milliseconds, which shows as an uneven speed at 120 Hz. */
    private long frameTime() {
        long ms = AnimationUtils.currentAnimationTimeMillis();
        return Math.abs(vsync / 1_000_000 - ms) <= 1 ? vsync : ms * 1_000_000;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        long now = SystemClock.uptimeMillis();
        boolean moving = running && subscribed && keyboard == NONE && selected == NONE;
        boolean opening = reveal.update(now);
        if (!opening && previous != null) endTransition();
        if (reveal.hasReturned()) {
            if (!returning) {
                returning = true;
                returnedAt = now;
                post(() -> { if (returning) listener.onBackgroundSwipe(BackgroundSwipe.RETURN); });
            } else if (now - returnedAt > 500) {
                // Nobody took the page back. Finish on the new one instead of leaving it half way.
                returning = false;
                reveal.release(0, true, now);
            }
        }
        tellOpen();
        boolean leaning = lean(now);
        if (leaning) {
            canvas.save();
            canvas.translate(leanX * dp, leanY * dp);
        }
        if (released != NONE && now - releasedAt >= settle()) released = NONE;
        if (moving) {
            long nanos = frameTime();
            float dt = lastFrame == 0 ? 1f/60 : Math.max(0, Math.min(.08f,(nanos-lastFrame)*1e-9f));
            if (steadyPace && lastFrame != 0 && pacing.strained(dt * 1000, now)) nextDisplayCheck = 0;
            seconds += dt;
            flow.step(dt,(float) seconds,hasSensor ? tilt.tx : 0f,hasSensor ? tilt.ty : (gravityEnabled ? 1f : 0f),false);
            float impact = flow.consumeImpact();
            if (collisionHaptics && haptics && !opening && (pressed == NONE || dragging)) {
                float pulse = contacts.sample(impact, now, saving);
                if (pulse > 0) {
                    buzz.play(pulse);
                    tilt.expectEcho(SystemClock.elapsedRealtimeNanos() + ImpactBuzz.echo(pulse) * 1_000_000L);
                }
            }
            if (impact > 480 && !opening && lighting())
                sparks.burst(flow.impactPointX(), flow.impactPointY(), impact);
            sparks.advance(dt);
            feelSqueeze();
            lastFrame = nanos;
        } else {
            lastFrame = 0;
            sparks.clear();
            if (running && keyboard == NONE && selected == NONE) flow.rest();
        }
        boolean gliding = false;
        if (running && !opening && flow.isRiver()) {
            long nanos = frameTime();
            float dt = streamed == 0 ? 1f/60 : Math.max(0, Math.min(.05f, (nanos - streamed) * 1e-9f));
            gliding = flow.advanceStream(dt, !moving);
            streamed = gliding ? nanos : 0;
            tellFront();
        } else streamed = 0;
        if (!opening) drawField(canvas, now, moving);
        if (opening) {
            float t = MobilePacing.ease(reveal.progress);
            if (lighting()) {
                canvas.save();
                canvas.translate(reveal.x * dp, reveal.y * dp);
                light.glow(canvas, (46 + t*76)*dp, (1-t)*.64f);
                canvas.restore();
            }
            if (!calm) {
                line.setAlpha((int)(70 * (1 - t)));
                float radius = reveal.expanding ? 15 + 75 * t : 80 - 63 * t;
                canvas.drawCircle(reveal.x * dp, reveal.y * dp, radius * dp, line);
                line.setAlpha(255);
            }
            for (int i = 0; i < departing.size(); i++) {
                Flow.Item old = departing.get(i);
                reveal.outgoing(old);
                if (reveal.opacity < .01f) break;
                // Every outgoing icon follows the same fade curve.
                if (i == 0) ink.setAlpha(Math.round(reveal.opacity * 255));
                Bitmap image = oldImages.get(i);
                if (image == null) continue;
                float r = .5f * old.size * dp * reveal.scale;
                float cx = reveal.drawX * dp, cy = reveal.drawY * dp;
                if (shadow && departing.size() <= SHADOW_LIMIT) {
                    float half = 1.24f * r;
                    rect.set(cx-half, cy+.15f*r-half, cx+half, cy+.15f*r+half);
                    canvas.drawBitmap(shade(), null, rect, ink);
                }
                rect.set(cx-r, cy-r, cx+r, cy+r);
                // The outgoing page keeps the rotation from its last frame.
                if (old.a != 0 && !old.isWidget() && !(calm && !gravityEnabled)) {
                    canvas.save();
                    canvas.rotate(old.a * RAD_TO_DEG, cx, cy);
                    canvas.drawBitmap(image, null, rect, ink);
                    canvas.restore();
                } else canvas.drawBitmap(image, null, rect, ink);
            }
            ink.setAlpha(255);
        }
        if (!opening && lighting()) light.draw(canvas,now);
        if (shadow && spotlight == null && (flow.isRiver() || ids.size() <= SHADOW_LIMIT)) drawShadows(canvas, now, opening);
        for (int i=0; i<ids.size(); i++) {
            if (i != pressed && (opening || nearness(items.get(i)) > 0)) drawIcon(canvas,i,now,opening);
        }
        if (valid(pressed)) drawIcon(canvas,pressed,now,false);
        for (int i = 0; i < sparks.count(); i++) {
            float heat = sparks.heat(i);
            thread.setAlpha((int) (235 * heat));
            canvas.drawCircle(sparks.x(i)*dp, sparks.y(i)*dp, (.5f + 1.4f*heat)*dp, thread);
        }
        if (!opening) drawName(canvas, now);
        if (leaning) canvas.restore();
        // No idle callbacks when covered, in accessibility mode, or when the pile has settled.
        if (running && !pendingFrame && (opening || gliding || leaning || (moving &&
                (pressed != NONE || released != NONE || gathering || now < activeUntil || !flow.isSleeping())))) {
            pendingFrame = true;
            // A fast roll or rebound can outlive a finger or sensor timer.
            boolean fast = opening || gliding || leaning || pressed != NONE || released != NONE || gathering
                    || now < activeUntil || flow.hasFastMotion();
            steadyPace = fast;
            requestPace(fast && smooth && !saving);
            // Refresh rates can change in place. Never schedule work just to poll
            // the display, particularly when a pile is sleeping.
            if (now >= nextDisplayCheck) configurePace(now);
            int delay = fast ? pacing.activeDelay : pacing.idleDelay;
            if (choreographer == null) choreographer = Choreographer.getInstance();
            if (delay == 0) choreographer.postFrameCallback(frame);
            else choreographer.postFrameCallbackDelayed(frame, delay);
        }
        // A sleeping pile accrues no simulation debt before its next impulse.
        if (!pendingFrame) {
            lastFrame = 0;
            steadyPace = false;
            requestPace(false);
        }
    }

    /** 0 outside the drawer, 1 well inside. Icons shrink and fade at both ends instead of being cut. */
    private float nearness(Flow.Item item) {
        if (item == null || !flow.isRiver()) return 1;
        float r = item.size * .5f, inside = Math.min(item.y, flow.sight() - item.y);
        return MobilePacing.ease((inside + .35f * r) / (1.35f * r));
    }

    private void tellOpen() {
        float moved = previous == null ? 1 : Math.min(1, reveal.progress);
        float open = flow == drawer ? moved : 1 - moved;
        if (open == openness) return;
        openness = open;
        listener.onReveal(open);
    }

    /** The scene goes a little way with a stroke and swings back when the finger leaves. */
    private boolean lean(long now) {
        if (leanX == 0 && leanY == 0 && leanVx == 0 && leanVy == 0) { leaned = 0; return false; }
        float dt = leaned == 0 ? 0 : Math.min(.05f, (now - leaned) * .001f);
        leaned = now;
        if (!subscribed) leanX = leanY = leanVx = leanVy = 0;
        else if (!emptyPress && dt > 0) {
            int steps = Math.max(1, (int) Math.ceil(dt / .004f));
            float h = dt / steps;
            for (int i = 0; i < steps; i++) {
                leanVx -= (240 * leanX + 15 * leanVx) * h;
                leanVy -= (240 * leanY + 15 * leanVy) * h;
                leanX += leanVx * h;
                leanY += leanVy * h;
            }
            if (Math.abs(leanX) + Math.abs(leanY) < .1f && Math.abs(leanVx) + Math.abs(leanVy) < 2)
                leanX = leanY = leanVx = leanVy = 0;
        }
        return true;
    }

    /** Rubber between the finger and the scene: free at first, never more than 38 dp. */
    private static float give(float d) { return 38 * d / (Math.abs(d) + 170); }

    /** From here on the finger holds the page that is coming, or the one that is leaving. */
    private void startLead(MotionEvent e, boolean down) {
        int id = e.getPointerId(0);
        swipeOriginX = e.getX() / getWidth();
        swipeOriginY = e.getY() / getHeight();
        drawerSwipe = true;
        lead(e, id, down, 0);
        listener.onBackgroundSwipe(down ? BackgroundSwipe.BACK : BackgroundSwipe.UP);
    }

    private void lead(MotionEvent e, int id, boolean down, float from) {
        leading = true;
        letGo = false;
        leadDown = down;
        leadMoved = from == 0;
        leadBase = from;
        leadFrom = e.getY();
        finger = id;
        if (flick != null) flick.recycle();
        flick = VelocityTracker.obtain();
        flick.addMovement(e);
    }

    private boolean followLead(MotionEvent e) {
        int action = e.getActionMasked();
        boolean lost = e.getPointerCount() != 1 || e.getPointerId(0) != finger || action == MotionEvent.ACTION_CANCEL;
        float sign = leadDown ? 1 : -1, unit = Math.min(PAGE_TRAVEL, getHeight() / dp * .5f) * dp;
        float at = lost ? reveal.progress : leadBase + sign * (e.getY() - leadFrom) / unit;
        if (Math.abs(e.getY() - leadFrom) > slop) leadMoved = true;
        if (!lost) {
            flick.addMovement(e);
            if (previous != null) {
                boolean before = reveal.progress > .5f;
                reveal.hold(at);
                if (before != reveal.progress > .5f) feel(HapticFeedbackConstants.CLOCK_TICK, HapticFeedbackConstants.CLOCK_TICK);
            }
        }
        if (lost || action == MotionEvent.ACTION_UP) {
            float speed = 0;
            if (!lost) {
                flick.computeCurrentVelocity(1000, 7000 * dp);
                speed = sign * flick.getYVelocity(finger) / unit;
            }
            // A touch without travel only stops the page for a moment.
            endLead(speed, !leadMoved || at + .16f * speed > .5f);
        }
        wake(300);
        invalidate();
        return true;
    }

    private void endLead(float speed, boolean on) {
        if (!leading) return;
        leading = false;
        finger = NONE;
        if (flick != null) flick.recycle();
        flick = null;
        if (previous != null) reveal.release(speed, on, SystemClock.uptimeMillis());
        else {
            // A flick can end before the other page is ready.
            letGo = true;
            leadSpeed = speed;
            forward = on;
        }
    }

    private void tellFront() {
        int first = flow.firstVisible();
        String id = valid(first) ? ids.get(first) : null;
        if (id == null || id.equals(front)) return;
        front = id;
        post(() -> { if (id.equals(front)) listener.onDrawerAt(id); });
    }

    /** A vertical stroke anywhere moves the drawer, also when it starts on an icon.
     * A sideways one still grabs the icon. True once the stream owns the gesture. */
    private boolean stream(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            endStream(0);
            if (e.getButtonState() == MotionEvent.BUTTON_SECONDARY) return false;
            flick = VelocityTracker.obtain();
            flick.addMovement(e);
            atTop = !flow.canScroll(-1);
            downX = e.getX();
            downY = streamY = e.getY();
            boolean caught = flow.catchStream(e.getX() / dp, streamY / dp);
            if (!caught) return false;
            // The touch that stops the stream never opens an app.
            cancelPress();
            streaming = true;
            finger = e.getPointerId(0);
            return true;
        }
        if (flick == null) return false;
        if (e.getPointerCount() != 1 || e.getPointerId(0) != finger || action == MotionEvent.ACTION_CANCEL) {
            boolean mine = streaming;
            endStream(0);
            if (mine) finger = NONE;
            return mine;
        }
        flick.addMovement(e);
        if (!streaming) {
            float dx = Math.abs(e.getX() - downX), dy = Math.abs(e.getY() - downY);
            if (dragging || gathering || action != MotionEvent.ACTION_MOVE || dy <= slop || dy < dx) {
                if (action == MotionEvent.ACTION_UP) endStream(0);
                return false;
            }
            int owner = finger;
            cancelPress();
            released = NONE;
            finger = owner;
            streaming = true;
            // Start from the edge of the slop, without a jump.
            streamY = downY + Math.signum(e.getY() - downY) * slop;
        }
        flow.pullStream((e.getY() - streamY) / dp, e.getX() / dp, e.getY() / dp, !subscribed);
        if (mayClose && atTop && subscribed && action == MotionEvent.ACTION_MOVE && flow.pulled() > 14) {
            endStream(0);
            startLead(e, true);
            return true;
        }
        streamY = e.getY();
        wake(300);
        invalidate();
        if (action == MotionEvent.ACTION_UP) {
            flick.computeCurrentVelocity(1000, 7000 * dp);
            float speed = flick.getYVelocity(finger) / dp;
            boolean leave = atTop && (flow.pulled() > 44 || flow.pulled() > 10 && speed > 900);
            endStream(leave ? 0 : speed);
            finger = NONE;
            if (leave) listener.onBackgroundSwipe(BackgroundSwipe.BACK);
        }
        return true;
    }

    private void endStream(float speed) {
        if (flick != null) flick.recycle();
        flick = null;
        if (streaming) {
            streaming = false;
            drawer.releaseStream(speed);
            wake(300);
            invalidate();
        }
    }

    @Override public boolean onGenericMotionEvent(MotionEvent e) {
        if (running && flow.isRiver() && !streaming && e.getActionMasked() == MotionEvent.ACTION_SCROLL) {
            float turn = e.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if (turn != 0) {
                flow.page(-turn * .16f);
                invalidate();
                return true;
            }
        }
        return super.onGenericMotionEvent(e);
    }

    @Override public boolean canScrollVertically(int direction) {
        return flow.canScroll(direction) || super.canScrollVertically(direction);
    }

    /** A tick when the rubber gives way and a firmer one when an icon slips out. */
    private void feelSqueeze() {
        float load = dragging && valid(pressed) ? items.get(pressed).skin.pressure() : 0;
        if (!squeezed && load > .13f) {
            squeezed = true;
            if (haptics) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        } else if (squeezed && load < .04f) {
            squeezed = false;
            if (haptics && dragging) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
    }

    /** Everything that lies behind the icons: links, waves and the gathering finger. */
    private void drawField(Canvas canvas, long now, boolean moving) {
        if (links && flow == home && !explore && ids.size() <= LINK_LIMIT) drawLinks(canvas);
        if (!moving) return;
        thread.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < flow.waveCount(); i++) {
            float fade = flow.waveFade(i);
            thread.setAlpha((int) ((calm ? 70 : 150) * fade * fade));
            thread.setStrokeWidth((calm ? 1 : 1 + 2.4f * fade) * dp);
            canvas.drawCircle(flow.waveX(i)*dp, flow.waveY(i)*dp, flow.waveRadius(i)*dp, thread);
        }
        if (gathering && links) drawPull(canvas, now);
        thread.setStyle(Paint.Style.STROKE);
        if (gathering && calm) {
            // Two hairlines: one lands around the finger, the other keeps breathing in.
            float at = now - gatherAt, grow = MobilePacing.ease(at / 260f);
            thread.setStrokeWidth(dp);
            thread.setAlpha((int) (105 * grow));
            canvas.drawCircle(holdX, holdY, (36 + 26 * MobilePacing.rebound(at / 620f)) * dp, thread);
            float t = at / 1500f % 1;
            thread.setAlpha((int) (62 * grow * 4 * t * (1 - t)));
            canvas.drawCircle(holdX, holdY, (36 + 44 * (1 - t) * (1 - t)) * dp, thread);
        } else if (gathering) {
            float grow = MobilePacing.ease((now - gatherAt) / 420f);
            if (lighting()) {
                canvas.save();
                canvas.translate(holdX, holdY);
                light.glow(canvas, (40 + 70*grow)*dp, .75f*grow);
                canvas.restore();
            }
            thread.setStrokeWidth(1.5f * dp);
            for (int i = 0; i < 3; i++) {
                float t = ((now - gatherAt) / 900f + i / 3f) % 1;
                thread.setAlpha((int) (125 * grow * t * (1 - t) * 4));
                canvas.drawCircle(holdX, holdY, (132 - 112*t)*dp, thread);
            }
        }
        thread.setStyle(Paint.Style.FILL);
    }

    private void drawLinks(Canvas canvas) {
        // Leave the diagonals out of a grid. They would cross behind every icon.
        float span = flow.isArranged() && !flow.isOrbiting() ? 1.72f : 2.35f;
        for (int i = 1; i < items.size(); i++) {
            Flow.Item a = items.get(i);
            float reach = a.size * span;
            for (int j = 0; j < i; j++) {
                Flow.Item b = items.get(j);
                float dx = b.x - a.x, dy = b.y - a.y, d2 = dx*dx + dy*dy;
                if (d2 >= reach*reach || d2 <= a.size*a.size) continue;
                float d = (float) Math.sqrt(d2);
                float near = Math.min(1, (reach - d) / (.3f * a.size)), inset = a.size * .5f / d;
                bonds.draw(canvas, (a.x + dx*inset) * dp, (a.y + dy*inset) * dp, (b.x - dx*inset) * dp, (b.y - dy*inset) * dp,
                        near, Math.max(a.impactStrength(), b.impactStrength()), saving ? 0 : seconds, i * 7 + j);
            }
        }
    }

    /** The magnet ties every icon in reach to the finger with the chosen connection. */
    private void drawPull(Canvas canvas, long now) {
        float grow = MobilePacing.ease((now - gatherAt - 90) / 320f), fx = holdX / dp, fy = holdY / dp;
        for (int i = 0; i < items.size(); i++) {
            Flow.Item a = items.get(i);
            if (a == null || nearness(a) < .5f) continue;
            float dx = fx - a.x, dy = fy - a.y, d = (float) Math.sqrt(dx*dx + dy*dy), r = a.size * .5f;
            if (d > PULL_REACH || d < r + 8) continue;
            float near = grow * Math.min(1, (PULL_REACH - d) / 70);
            bonds.draw(canvas, (a.x + dx*r/d) * dp, (a.y + dy*r/d) * dp, holdX, holdY, near, a.impactStrength(), saving ? 0 : seconds, i * 5 + 3);
        }
    }

    /** The name of the icon selected with a keyboard. Touching an icon never shows it. */
    private void drawName(Canvas canvas, long now) {
        int target = pressed == NONE ? keyboard : NONE;
        if (!valid(target) || upright[target] || explore) { named = NONE; return; }
        if (named != target) {
            named = target;
            namedAt = now;
            CharSequence fitted = TextUtils.ellipsize(displayName(target), nameInk,
                    Math.max(1, Math.min(220 * dp, getWidth() - 48 * dp)), TextUtils.TruncateAt.END);
            name = fitted.toString();
            nameWidth = nameInk.measureText(name);
        }
        float show = subscribed ? MobilePacing.ease((now - namedAt) / 130f) : 1;
        Flow.Item item = items.get(target);
        float tall = nameInk.descent() - nameInk.ascent() + 11 * dp;
        float half = nameWidth * .5f + 13 * dp;
        float cx = Math.max(half + 4*dp, Math.min(getWidth() - half - 4*dp, item.x * dp));
        float gap = item.size * .56f * dp + 11 * dp;
        float cy = item.y * dp - gap - tall * .5f;
        if (cy - tall * .5f < 4 * dp) cy = item.y * dp + gap + tall * .5f;
        rect.set(cx - half, cy - tall*.5f, cx + half, cy + tall*.5f);
        namePlate.setColor(0xff101a28);
        namePlate.setAlpha((int) (238 * show));
        canvas.drawRoundRect(rect, tall*.5f, tall*.5f, namePlate);
        thread.setStyle(Paint.Style.STROKE);
        thread.setStrokeWidth(dp);
        thread.setAlpha((int) (105 * show));
        canvas.drawRoundRect(rect, tall*.5f, tall*.5f, thread);
        thread.setStyle(Paint.Style.FILL);
        nameInk.setAlpha((int) (255 * show));
        canvas.drawText(name, cx - nameWidth*.5f, cy - (nameInk.ascent() + nameInk.descent())*.5f, nameInk);
    }

    /** Duplicated names carry their package for TalkBack. The label only needs the name. */
    private String displayName(int i) {
        String full = label(i), id = ids.get(i);
        return full.endsWith(", " + id) ? full.substring(0, full.length() - id.length() - 2) : full;
    }

    /** One blurred disc for the whole process, 36 KiB. */
    private static Bitmap shade() {
        if (shade == null) {
            Bitmap image = Bitmap.createBitmap(SHADOW_EDGE, SHADOW_EDGE, Bitmap.Config.ARGB_8888);
            Paint soft = new Paint(Paint.ANTI_ALIAS_FLAG);
            float half = SHADOW_EDGE * .5f;
            soft.setShader(new android.graphics.RadialGradient(half, half, half,
                    new int[]{0x8c000000, 0x86000000, 0x4a000000, 0x16000000, 0}, new float[]{0, .66f, .80f, .91f, 1},
                    android.graphics.Shader.TileMode.CLAMP));
            new Canvas(image).drawCircle(half, half, half, soft);
            shade = image;
        }
        return shade;
    }

    /** All shadows lie under all icons, so none falls on a neighbour. The held icon floats higher. */
    private void drawShadows(Canvas canvas, long now, boolean opening) {
        Bitmap soft = shade();
        for (int i = 0; i < ids.size(); i++) {
            Flow.Item item = items.get(i);
            if (item == null || item.born > 1 || images.get(i) == null) continue;
            float near = nearness(item);
            float x = item.x, y = item.y, size = item.size, strength = 1;
            if (opening) {
                // The page can stop halfway, so each shadow travels under its own icon.
                near = 1 - (1 - near) * MobilePacing.ease(reveal.progress * 1.5f);
                positionInTransition(i, item);
                x = reveal.drawX;
                y = reveal.drawY;
                size *= Math.max(0, reveal.scale);
                strength = reveal.opacity;
            }
            if (near <= 0 || strength < .01f || size <= 0) continue;
            float lift = i == pressed && dragging ? MobilePacing.ease((now - dragAt) / 125f) : 0;
            float half = size * dp * (.62f + .10f * lift);
            float cx = x * dp, cy = (y + size * (.075f + .10f * lift)) * dp;
            if (near < 1) half *= .8f + .2f * near;
            rect.set(cx - half, cy - half, cx + half, cy + half);
            ink.setAlpha(Math.round(255 * Math.min(1, strength) * near * near));
            canvas.drawBitmap(soft, null, rect, ink);
        }
        ink.setAlpha(255);
    }

    private void drawIcon(Canvas canvas, int i, long now, boolean opening) {
        Flow.Item item = items.get(i);
        Bitmap bitmap = images.get(i);
        if (item == null || bitmap == null) return;
        float x = item.x, y = item.y, size = item.size * dp;
        boolean faded = false;
        float edge = nearness(item);
        // While the drawer opens, the ones that end outside it fade on the way there.
        if (opening) edge = 1 - (1 - edge) * MobilePacing.ease(reveal.progress * 1.5f);
        if (edge < 1) {
            faded = true;
            ink.setAlpha(Math.round(255 * edge));
            size *= .8f + .2f * edge;
        }
        if (opening) {
            positionInTransition(i, item);
            int alpha = Math.round(reveal.opacity * 255 * edge);
            if (reveal.scale <= .01f || alpha == 0) return;
            faded = alpha != 255;
            if (faded) ink.setAlpha(alpha);
            x = reveal.drawX;
            y = reveal.drawY;
            size *= reveal.scale;
        } else if (spotlight != null && flow == drawer) {
            float t = subscribed ? MobilePacing.ease((now - spotAt) / 160f) : 1;
            if (!spotlight.contains(ids.get(i))) {
                faded = true;
                ink.setAlpha(Math.round(255 * edge * (1 - .84f * t)));
            }
        }
        if (item.born > 1 && !opening) {
            float t = subscribed ? (now - item.born) / (calm ? 420f : 380f) : 1;
            if (t >= 1) item.born = 1;
            else if (calm) {
                faded = true;
                ink.setAlpha(Math.round(255 * edge * MobilePacing.ease(t * 3)));
                size *= 1 - .4f * MobilePacing.rebound(t);
                activeUntil = Math.max(activeUntil, now + 60);
            }
            else {
                // Past full size and back, like a drop that has just landed.
                float r = 1 - Math.max(0, t);
                size *= Math.max(.05f, 1 - r*r*r*(1 - 2.6f * (1 - r)));
                activeUntil = Math.max(activeUntil, now + 60);
            }
        }
        float impact = !calm && !opening && subscribed && !saving && i != pressed ? item.impactStrength() : 0;
        Squash skin = item.skin;
        boolean rubber = softness > 0 && physics && subscribed && !opening;
        float squash = rubber ? skin.amount(softness) : 0;
        float shrink = rubber ? skin.shrink() : 1;
        if (squash < .006f && shrink > .994f && Math.abs(skin.leanX()) + Math.abs(skin.leanY()) < .15f) rubber = false;
        // Widget text and playback arrows stay upright even when a throw
        // imparts spin. Momentum and collision response stay identical.
        float rotation = upright[i] || calm && !gravityEnabled ? 0 : item.a * RAD_TO_DEG;
        boolean focused = i == keyboard || i == selected;
        // Stationary or barely tilting artwork needs one draw, no matrix stack.
        if (i != pressed && i != released && !focused && !rubber && impact < .025f && Math.abs(rotation) < .24f) {
            float half = size*.5f, cx = x*dp, cy = y*dp;
            rect.set(cx-half,cy-half,cx+half,cy+half);
            canvas.drawBitmap(bitmap,null,rect,ink);
            if (!opening) shine(canvas, cx, cy, half);
            if (faded) ink.setAlpha(255);
            return;
        }
        canvas.save();
        canvas.translate(x * dp,y * dp);
        if (rubber) {
            // Flatten along the contact, bulge across it and keep the artwork upright.
            canvas.translate(skin.leanX() * dp, skin.leanY() * dp);
            float turn = skin.axis() * RAD_TO_DEG;
            canvas.rotate(turn);
            canvas.scale(Squash.along(squash) * shrink, Squash.across(squash) * shrink);
            canvas.rotate(-turn);
        }
        if (i == released) {
            float t = MobilePacing.ease((now - releasedAt) / 240f);
            float r = 1 - t;
            size *= 1 + (releaseScale - 1) * (calm ? MobilePacing.rebound((now - releasedAt) / (float) SETTLE_MS)
                    : r*r*(3.25f*r - 2.25f));
            if (lighting()) light.glow(canvas, size*.93f, r*.52f);
        }
        if (i == pressed) {
            size *= pressScale(now);
            if (lighting()) light.glow(canvas, size*(dragging ? 1.04f : .91f),
                    MobilePacing.ease((now-downAt)/95f) * (dragging ? .85f : .55f));
        }
        if (i == pressed || focused) canvas.save();
        if (impact >= .025f) {
            // Compress briefly along the contact normal. The icon is always
            // drawn from its original bitmap, with a circular resting shape.
            float axis = (float) Math.atan2(item.impactY(),item.impactX()) * RAD_TO_DEG;
            canvas.rotate(axis);
            if (softness == 0) canvas.scale(1 - .047f*impact, 1 + .035f*impact);
            if (lighting() && impact >= .10f) light.contact(canvas, size*.5f, impact);
            rotation -= axis;
        }
        if (rotation != 0) canvas.rotate(rotation);
        float half = size*.5f;
        rect.set(-half,-half,half,half);
        canvas.drawBitmap(bitmap,null,rect,ink);
        if (!opening) {
            // The light stays in the room while the icon turns under it.
            if (impact >= .025f) canvas.rotate(-(float) Math.atan2(item.impactY(),item.impactX()) * RAD_TO_DEG - rotation);
            else if (rotation != 0) canvas.rotate(-rotation);
            shine(canvas, 0, 0, half);
        }
        if (faded) ink.setAlpha(255);
        if (i == pressed || focused) {
            canvas.restore();
            // Keep feedback flush with the art, including during the press spring.
            final float rim = Math.max(0, (size - line.getStrokeWidth()) * .5f);
            if (i == pressed && dragging) {
                line.setAlpha((int)(135 * MobilePacing.ease((now - dragAt) / 100f)));
                canvas.drawCircle(0,0,rim,line);
                line.setAlpha(255);
            } else if (i == pressed && subscribed && now - downAt > 130) {
                float progress = Math.min(1f, (now - downAt - 130f) / (longPress - 130f));
                rect.set(-rim,-rim,rim,rim);
                canvas.drawArc(rect,-90,360f*progress,false,line);
            } else if (focused && i != pressed) {
                canvas.drawCircle(0,0,rim,line);
            }
        }
        canvas.restore();
    }

    /** A reflection that slides across the ball as the phone tilts. */
    private void shine(Canvas canvas, float cx, float cy, float radius) {
        // It belongs to the relief, so it stays without the effects. Power saving drops it.
        if (saving || !subscribed || !flow.isRiver() && items.size() > 64) return;
        float sx = -.20f - .34f * tilt.tx, sy = -.26f - .34f * tilt.ty;
        float reach = (float) Math.sqrt(sx*sx + sy*sy);
        if (reach > .42f) { sx *= .42f / reach; sy *= .42f / reach; }
        light.sheen(canvas, cx + sx*radius, cy + sy*radius, radius * .57f);
    }

    private float pressScale(long now) {
        // The finger, drag and release share this scale. Widget readings keep
        // their diameter throughout the gesture, including the release spring.
        if (upright[pressed]) return 1f;
        if (!subscribed) return .93f;
        if (calm) return dragging ? 1.08f + (fromScale - 1.08f) * MobilePacing.rebound((now - dragAt) / (float) SETTLE_MS)
                : 1f - .08f * MobilePacing.ease((now - downAt) / 110f);
        if (!dragging) return 1f - .075f * MobilePacing.ease((now - downAt) / 95f);
        return fromScale + (1.09f - fromScale) * MobilePacing.ease((now - dragAt) / 125f);
    }

    private int settle() { return calm ? SETTLE_MS : 240; }

    /** Android's own effects, so each phone uses the strength it was tuned for. */
    private void feel(int effect, int older) {
        if (haptics) performHapticFeedback(android.os.Build.VERSION.SDK_INT >= 30 ? effect : older);
    }

    private boolean valid(int i) { return i >= 0 && i < ids.size(); }

    private void positionInTransition(int i, Flow.Item item) {
        Flow.Item shared = origins.get(i);
        if (shared != null) reveal.pin(shared, item);
        else reveal.place(item.x, item.y, i);
    }

    private int hit(float x, float y) {
        float nearest = Float.POSITIVE_INFINITY;
        int result = NONE;
        for (int i=0; i<ids.size(); i++) {
            Flow.Item it = items.get(i);
            if (it == null) continue;
            float cx = it.x, cy = it.y, size = it.size;
            if (previous != null) {
                if (images.get(i) == null) continue;
                positionInTransition(i, it);
                cx = reveal.drawX;
                cy = reveal.drawY;
                size *= reveal.scale;
            }
            float dx=x/dp-cx, dy=y/dp-cy, d=dx*dx+dy*dy;
            // Do not claim the visible gaps between large favourites.
            float target = Math.max(24, size * .5f);
            if (d <= target*target && d < nearest) {
                nearest = d;
                result = i;
            }
        }
        return result;
    }

    private void finishPress(float vx, float vy) {
        removeCallbacks(hold);
        // The page can change under the finger that carries it.
        if (!leading) finger = NONE;
        stopGathering();
        emptyPress = false;
        nearby = NONE;
        if (pressed != NONE && subscribed) {
            releasedAt = SystemClock.uptimeMillis();
            releaseScale = pressScale(releasedAt);
            released = pressed;
        }
        dragging = false;
        if (tracker != null) {
            tracker.recycle();
            tracker = null;
        }
        if (pressed != NONE) {
            if (vx != 0 || vy != 0) {
                flow.release(vx,vy,downX/dp-startX,downY/dp-startY);
                light.release(releasedAt);
            } else {
                flow.release(0,0);
                light.clear();
            }
            pressed = NONE;
            placed |= home.consumeReseat();
            invalidate();
        }
        removeCallbacks(keepOrder);
        if (placed) postDelayed(keepOrder, 900);
    }

    // Saving the order rebuilds the page. Wait until the hand has finished.
    private final Runnable keepOrder = new Runnable() {
        @Override public void run() {
            removeCallbacks(this);
            if (!placed) return;
            placed = false;
            java.util.List<String> order = home.seating();
            if (order != null) listener.onOrder(order);
        }
    };

    private void cancelPress() { finishPress(0,0); }

    /** The surface goes away or changes size. Nothing may keep following a finger. */
    private void cancelGesture() {
        cancelPress();
        endLead(0, true);
        letGo = false;
        endStream(0);
    }

    private final Runnable gather = new Runnable() {
        @Override public void run() {
            if (!running || !subscribed || !emptyPress || pressed != NONE) return;
            gathering = true;
            gatherAt = SystemClock.uptimeMillis();
            flow.attract(holdX / dp, holdY / dp);
            if (haptics) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            wake(400);
            invalidate();
        }
    };

    private void stopGathering() {
        removeCallbacks(gather);
        if (!gathering) return;
        gathering = false;
        flow.stopAttracting();
        wake(500);
    }

    private void track(float x, float y, long at) {
        if (at < lastTouch) return;
        float dx = x-downX, dy = y-downY;
        throwVelocity.add(at, x/dp, y/dp);
        if (!dragging && dx*dx + dy*dy > slop*slop) {
            removeCallbacks(hold);
            if (!subscribed && physics) { cancelPress(); return; }
            dragAt = at;
            fromScale = pressScale(at);
            dragging = true;
            if (lighting()) light.start(items.get(pressed),at);
            feel(HapticFeedbackConstants.GESTURE_START, HapticFeedbackConstants.CLOCK_TICK);
        }
        if (dragging) {
            flow.drag(startX+dx/dp,startY+dy/dp,Math.max(1,at-lastTouch) * .001f);
            if (home.consumeReseat()) {
                placed = true;
                if (haptics) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            }
        }
        lastTouch = at;
    }

    private final Runnable hold = new Runnable() {
        @Override public void run() {
            if (!running) return;
            if (emptyPress && nearby == NONE && flow == home) {
                cancelPress();
                if (haptics) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                rememberOrigin();
                listener.onBackgroundSwipe(BackgroundSwipe.HOLD);
                return;
            }
            if (!valid(pressed)) return;
            int id = pressed;
            cancelPress();
            activate(id,true);
        }
    };

    /** Visible square of an icon in the pixels of this view. Empty for an unknown one. */
    public Rect iconBounds(String id) {
        Flow.Item item = flow.get(id);
        if (item == null) return new Rect();
        float r = item.size * .5f;
        return new Rect(Math.round((item.x - r) * dp), Math.round((item.y - r) * dp),
                Math.round((item.x + r) * dp), Math.round((item.y + r) * dp));
    }

    private void rememberOrigin() {
        swipeOriginX = Math.max(0, Math.min(1, downX / getWidth()));
        swipeOriginY = Math.max(0, Math.min(1, downY / getHeight()));
        drawerSwipe = true;
    }

    /** Without an action for it, a long press on the background stays silent. */
    public void setBackgroundHold(boolean enabled) {
        if (holdBackground == enabled) return;
        holdBackground = enabled;
        if (!enabled && emptyPress) removeCallbacks(hold);
    }

    static boolean acceptsTap(String id) {
        return !id.startsWith(WIDGET_PREFIX) || (WIDGET_PREFIX + "previous").equals(id)
                || (WIDGET_PREFIX + "play").equals(id) || (WIDGET_PREFIX + "next").equals(id);
    }

    private boolean activate(int index, boolean menu) {
        if (!running || !valid(index)) return false;
        String id = ids.get(index);
        Flow.Item item = flow.get(id);
        if (item == null) return false;
        if (menu) {
            if (haptics) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            listener.onHold(id,item.x*dp,item.y*dp);
        } else {
            if (!acceptsTap(id)) return false;
            super.performClick();
            if (haptics) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            if (app(index)) {
                launched = id;
                launchedAt = SystemClock.uptimeMillis();
                flow.wobble(id, .55f);
            }
            if ("drawer".equals(id)) drawerSwipe = false;
            listener.onTap(id);
        }
        return true;
    }

    @Override public boolean performClick() {
        return activate(keyboard,false);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!running) return false;
        if (leading) return followLead(e);
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            letGo = false;
            // Catch the page in flight. Near its end a touch already belongs to the icons.
            if (previous != null && subscribed && e.getPointerCount() == 1 && (returning || reveal.progress < .86f)) {
                cancelPress();
                if (returning) return false;
                lead(e, e.getPointerId(0), !reveal.expanding, reveal.progress);
                reveal.hold(reveal.progress);
                return true;
            }
        }
        if (flow.isRiver() && stream(e)) return true;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                cancelPress();
                removeCallbacks(keepOrder);
                keyboard = NONE;
                if (e.getPointerCount() != 1) return false;
                // Use the last drawn frame. Advancing to eventTime before picking can
                // select a neighbour on high density layouts during the final glide.
                downX = e.getX(); downY = e.getY();
                pressed = hit(downX,downY);
                if (pressed != NONE && previous == null && !explore && e.getButtonState() == 0) {
                    Flow.Item target = items.get(pressed);
                    float dx = downX / dp - target.x, dy = downY / dp - target.y;
                    if (dx * dx + dy * dy > target.size * target.size * .25f) {
                        nearby = pressed;
                        pressed = NONE;
                    }
                }
                if (previous != null) endTransition();
                released = NONE;
                if (pressed == NONE) {
                    emptyPress = !explore && e.getButtonState() == 0;
                    strokeX = downX / dp;
                    strokeY = downY / dp;
                    strokeVx = strokeVy = 0;
                    strokeAt = e.getEventTime();
                    holdX = downX;
                    holdY = downY;
                    if (emptyPress && magnet && physics && subscribed && nearby == NONE && (flow.isRiver() || ids.size() <= GATHER_LIMIT))
                        postDelayed(gather, GATHER_MS);
                    downAt = e.getEventTime();
                    finger = e.getPointerId(0);
                    if (emptyPress && nearby == NONE && flow == home) {
                        drawerSwipe = false;
                        if (holdBackground)
                            postDelayed(hold, Math.max(0, downAt + longPress - SystemClock.uptimeMillis()));
                    }
                    invalidate();
                    return true;
                }
                if ((e.getButtonState() & MotionEvent.BUTTON_SECONDARY) != 0) {
                    int target = pressed;
                    cancelPress();
                    return activate(target,true);
                }
                finger = e.getPointerId(0);
                downAt = lastTouch = e.getEventTime();
                Flow.Item item = flow.get(ids.get(pressed));
                startX = item.x;
                startY = item.y;
                flow.grab(ids.get(pressed));
                throwVelocity.start(downAt,downX/dp,downY/dp);
                light.clear();
                tracker = VelocityTracker.obtain();
                tracker.addMovement(e);
                postDelayed(hold, Math.max(0, downAt + longPress - SystemClock.uptimeMillis()));
                wake(420);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
            case MotionEvent.ACTION_UP:
                if (pressed == NONE && !emptyPress) return true;
                if (e.getPointerCount() != 1 || e.getPointerId(0) != finger) {
                    cancelPress();
                    return true;
                }
                float dx = e.getX()-downX, dy = e.getY()-downY;
                if (emptyPress) {
                    if (gathering) {
                        holdX = e.getX();
                        holdY = e.getY();
                        if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                            boolean charged = SystemClock.uptimeMillis() - gatherAt > 180;
                            finishPress(0,0);
                            if (charged) {
                                flow.wave(holdX/dp, holdY/dp, calm ? 780 : 1500);
                                if (haptics) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                                wake(1000);
                            }
                        } else flow.attract(holdX/dp, holdY/dp);
                        invalidate();
                        return true;
                    }
                    long pause = e.getEventTime() - strokeAt;
                    if (e.getActionMasked() == MotionEvent.ACTION_MOVE && pause > 0) {
                        float at = e.getX() / dp, up = e.getY() / dp;
                        strokeVx = .45f * strokeVx + .55f * (at - strokeX) * 1000 / pause;
                        strokeVy = .45f * strokeVy + .55f * (up - strokeY) * 1000 / pause;
                        strokeX = at;
                        strokeY = up;
                        strokeAt = e.getEventTime();
                    }
                    boolean still = dx*dx + dy*dy <= slop*slop;
                    if (!still) {
                        nearby = NONE;
                        removeCallbacks(gather);
                        removeCallbacks(hold);
                        if (flow == home && subscribed) {
                            if (mayOpen && e.getActionMasked() == MotionEvent.ACTION_MOVE && -dy > Math.abs(dx) * 1.2f) {
                                finishPress(0,0);
                                startLead(e, false);
                                return true;
                            }
                            if (physics) {
                                leanX = give(dx / dp);
                                leanY = give(dy / dp);
                                wake(200);
                                invalidate();
                            }
                        }
                    }
                    if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                        if (!still && flow == home && subscribed && physics) {
                            // The icons keep part of the speed that the finger had when it left.
                            if (pause < 60) {
                                flow.shove(.16f * strokeVx, .16f * strokeVy);
                                leanVx = Math.max(-260, Math.min(260, .12f * strokeVx));
                                leanVy = Math.max(-260, Math.min(260, .12f * strokeVy));
                            }
                            wake(900);
                        }
                        int tap = nearby;
                        finishPress(0,0);
                        if (tap != NONE) return activate(tap, e.getEventTime()-downAt >= longPress);
                        BackgroundSwipe action = BackgroundSwipe.resolve(
                                dx, dy, dp, e.getEventTime() - downAt, flow == drawer);
                        if (still && flow == home && e.getEventTime() - downAt < longPress) {
                            long at = e.getEventTime();
                            if (BackgroundSwipe.pairs(at - tappedAt, downX - tappedX, downY - tappedY, dp)) {
                                tappedAt = Long.MIN_VALUE / 2;
                                action = BackgroundSwipe.DOUBLE_TAP;
                            } else {
                                tappedAt = at;
                                tappedX = downX;
                                tappedY = downY;
                            }
                        }
                        // Any of these may open the drawer. Let it grow from the finger.
                        if (action != null && flow == home) {
                            rememberOrigin();
                        }
                        if (still && tapWave && physics && subscribed) {
                            flow.wave(downX/dp, downY/dp, calm ? 170 : 230);
                            wake(850);
                            invalidate();
                        }
                        if (action != null) listener.onBackgroundSwipe(action);
                    }
                    return true;
                }
                tracker.addMovement(e);
                // Keep turns in batched finger events. Bound the work on very
                // dense drawers, leaving the full stream to VelocityTracker.
                int history = e.getHistorySize();
                int budget = items.size() > 160 ? 2 : 5;
                // A short excursion can begin and end between two scheduled samples.
                // Always see its first slop crossing, even if the pointer has returned
                // to the centre by ACTION_UP. Keep the same budget for costly drags.
                int first = 0;
                if (!dragging && history > budget) {
                    for (int k = 0; k < history; ++k) {
                        float hx = e.getHistoricalX(k) - downX;
                        float hy = e.getHistoricalY(k) - downY;
                        if (hx*hx + hy*hy <= slop*slop) continue;
                        track(e.getHistoricalX(k), e.getHistoricalY(k), e.getHistoricalEventTime(k));
                        if (pressed == NONE) return true;
                        first = k+1;
                        --budget;
                        break;
                    }
                }
                int samples = Math.min(history - first, budget);
                for (int h = 0; h < samples; h++) {
                    int k = first + (h+1)*(history-first)/samples - 1;
                    track(e.getHistoricalX(k),e.getHistoricalY(k),e.getHistoricalEventTime(k));
                    if (pressed == NONE) return true;
                }
                track(e.getX(),e.getY(),e.getEventTime());
                if (pressed == NONE) return true;
                if (dragging) invalidate();
                if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                    if (dragging) {
                        tracker.computeCurrentVelocity(1000, 2600*dp);
                        throwVelocity.finish(tracker.getXVelocity(finger)/dp, tracker.getYVelocity(finger)/dp);
                        finishPress(throwVelocity.vx,throwVelocity.vy);
                        feel(HapticFeedbackConstants.GESTURE_END, HapticFeedbackConstants.CLOCK_TICK);
                        wake(320);
                    } else {
                        int target = pressed;
                        cancelPress();
                        activate(target,e.getEventTime()-downAt >= longPress);
                    }
                }
                return true;
            default:
                cancelPress();
                return true;
        }
    }

    /** Arrows follow the current positions, Tab follows stable pin order. */
    private int neighbor(int key) {
        boolean reverse = key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_UP;
        if (!valid(keyboard)) return reverse ? ids.size()-1 : 0;
        Flow.Item origin = flow.get(ids.get(keyboard));
        boolean horizontal = key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT;
        int target = keyboard;
        float best = Float.POSITIVE_INFINITY;
        for (int i = 0; i < ids.size(); i++) {
            if (i == keyboard) continue;
            Flow.Item item = items.get(i);
            float dx = item.x - origin.x, dy = item.y - origin.y;
            float forward = (horizontal ? dx : dy) * (reverse ? -1 : 1);
            if (forward < 3) continue;
            float across = horizontal ? dy : dx;
            float cost = forward * forward + 3 * across * across;
            if (cost < best) { best = cost; target = i; }
        }
        return target;
    }

    @Override public boolean onKeyDown(int key, KeyEvent event) {
        if (!running) return super.onKeyDown(key,event);
        if (key == KeyEvent.KEYCODE_ESCAPE && keyboard != NONE) {
            keyboard = NONE;
            invalidate();
            return true;
        }
        if (key == KeyEvent.KEYCODE_TAB || key == KeyEvent.KEYCODE_DPAD_LEFT ||
                key == KeyEvent.KEYCODE_DPAD_RIGHT || key == KeyEvent.KEYCODE_DPAD_UP ||
                key == KeyEvent.KEYCODE_DPAD_DOWN) {
            cancelPress();
            light.clear();
            if (key == KeyEvent.KEYCODE_TAB) {
                int delta = event.isShiftPressed() ? -1 : 1;
                keyboard = keyboard == NONE ? (delta < 0 ? ids.size()-1 : 0) :
                        (keyboard + ids.size() + delta) % ids.size();
            } else keyboard = neighbor(key);
            flow.seek(ids.get(keyboard), false);
            invalidate();
            return true;
        }
        if (keyboard != NONE && (key == KeyEvent.KEYCODE_ENTER || key == KeyEvent.KEYCODE_DPAD_CENTER ||
                key == KeyEvent.KEYCODE_SPACE || key == KeyEvent.KEYCODE_MENU)) {
            if (event.getRepeatCount() == 0) activate(keyboard,event.isShiftPressed() || key == KeyEvent.KEYCODE_MENU);
            return true;
        }
        if ((key == KeyEvent.KEYCODE_PAGE_DOWN || key == KeyEvent.KEYCODE_PAGE_UP) && flow.isRiver()) {
            flow.page(key == KeyEvent.KEYCODE_PAGE_DOWN ? .85f : -.85f);
            invalidate();
            return true;
        }
        return super.onKeyDown(key,event);
    }

    private String label(int i) {
        String id = ids.get(i);
        switch (id) {
            case "terminal": return "Terminal";
            case "debian": return "Debian, abrir Xfce";
            case "wrench": return "Ajustes del launcher";
            case "drawer": return "Todas las aplicaciones";
            default: return labels[i] != null ? labels[i] : id;
        }
    }

    private static boolean systemAction(String id) {
        return "drawer".equals(id) || "terminal".equals(id)
                || "debian".equals(id) || "wrench".equals(id)
                || "back".equals(id) || "find".equals(id);
    }

    private boolean app(int i) {
        return valid(i) && !upright[i] && !systemAction(ids.get(i));
    }

    private void announce(int i, int type) {
        ViewParent parent = getParent();
        if (!valid(i) || parent == null || accessibility == null || !accessibility.isEnabled()) return;
        AccessibilityEvent ev = AccessibilityEvent.obtain(type);
        ev.setSource(this,i);
        ev.setClassName(acceptsTap(ids.get(i)) ? Button.class.getName() : TextView.class.getName());
        ev.setPackageName(getContext().getPackageName());
        ev.setContentDescription(label(i));
        ev.setEnabled(true);
        parent.requestSendAccessibilityEvent(this,ev);
    }

    /** Move at once for a screen reader, which reads the bounds right away. */
    private void announceScroll() {
        if (!flow.isRiver()) return;
        while (flow.advanceStream(.1f, true)) { }
        sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_SCROLLED);
        invalidate();
    }

    private void clearVirtualFocus() {
        announce(selected,AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED);
        announce(hovered,AccessibilityEvent.TYPE_VIEW_HOVER_EXIT);
        selected = hovered = NONE;
    }

    @Override public boolean dispatchHoverEvent(MotionEvent e) {
        if (!running || !talkBack()) return super.dispatchHoverEvent(e);
        int target = e.getActionMasked() == MotionEvent.ACTION_HOVER_EXIT ? NONE : hit(e.getX(),e.getY());
        if (target != hovered) {
            announce(target,AccessibilityEvent.TYPE_VIEW_HOVER_ENTER);
            announce(hovered,AccessibilityEvent.TYPE_VIEW_HOVER_EXIT);
            hovered = target;
        }
        return true;
    }

    // The accessible children draw no extra UI. Touch exploration freezes the scene.
    @Override public AccessibilityNodeProvider getAccessibilityNodeProvider() { return nodes; }

    private final AccessibilityNodeProvider nodes = new AccessibilityNodeProvider() {
        @Override public AccessibilityNodeInfo createAccessibilityNodeInfo(int id) {
            if (id == HOST_VIEW_ID) {
                AccessibilityNodeInfo info = AccessibilityNodeInfo.obtain(FloatingHome.this);
                onInitializeAccessibilityNodeInfo(info);
                if (running) {
                    for (int i=0;i<ids.size();i++) info.addChild(FloatingHome.this,i);
                    info.setScrollable(flow.canScroll(1) || flow.canScroll(-1));
                    if (flow.canScroll(1)) info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
                    if (flow.canScroll(-1)) info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
                    if (flow == home && !ids.contains("drawer"))
                        info.addAction(new AccessibilityNodeInfo.AccessibilityAction(OPEN_DRAWER,"Abrir el cajón de apps"));
                    if (flow == home)
                        info.addAction(new AccessibilityNodeInfo.AccessibilityAction(OPEN_NOTIFICATIONS,"Abrir notificaciones de Android"));
                    if (!ids.contains("find"))
                        info.addAction(new AccessibilityNodeInfo.AccessibilityAction(OPEN_SEARCH,"Buscar una aplicación"));
                }
                return info;
            }
            if (!running || !valid(id)) return null;
            Flow.Item item = flow.get(ids.get(id));
            if (item == null) return null;
            AccessibilityNodeInfo info = AccessibilityNodeInfo.obtain(FloatingHome.this,id);
            info.setParent(FloatingHome.this);
            info.setSource(FloatingHome.this,id);
            boolean clickable = acceptsTap(ids.get(id));
            info.setClassName(clickable ? Button.class.getName() : TextView.class.getName());
            info.setPackageName(getContext().getPackageName());
            info.setContentDescription(label(id));
            info.setEnabled(true);
            info.setVisibleToUser(nearness(item) > .3f);
            info.setClickable(clickable);
            info.setFocusable(true);
            info.setAccessibilityFocused(selected == id);
            if (clickable) info.addAction(AccessibilityNodeInfo.ACTION_CLICK);
            if (app(id)) {
                info.setLongClickable(true);
                info.addAction(AccessibilityNodeInfo.ACTION_LONG_CLICK);
            }
            info.addAction(selected == id ? AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS
                    : AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS);
            int x = Math.round(item.x*dp), y = Math.round(item.y*dp);
            int radius = Math.round(Math.max(24,item.size*.53f)*dp);
            Rect r = new Rect(x-radius,y-radius,x+radius,y+radius);
            info.setBoundsInParent(r);
            int[] pos = new int[2];
            getLocationOnScreen(pos);
            r.offset(pos[0],pos[1]);
            info.setBoundsInScreen(r);
            return info;
        }

        @Override public AccessibilityNodeInfo findFocus(int focus) {
            return focus == AccessibilityNodeInfo.FOCUS_ACCESSIBILITY && valid(selected)
                    ? createAccessibilityNodeInfo(selected) : null;
        }

        @Override public boolean performAction(int id, int action, Bundle args) {
            if (!running) return false;
            if (id == HOST_VIEW_ID) {
                if (action == OPEN_DRAWER && flow == home) listener.onTap("drawer");
                else if (action == OPEN_NOTIFICATIONS && flow == home)
                    listener.onTap("notifications");
                else if (action == OPEN_SEARCH) listener.onTap("find");
                else if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                        || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
                    boolean moved = flow.page(action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? .8f : -.8f);
                    if (moved) announceScroll();
                    return moved;
                }
                else return FloatingHome.this.performAccessibilityAction(action, args);
                return true;
            }
            if (!valid(id)) return false;
            if (action == AccessibilityNodeInfo.ACTION_CLICK) return activate(id,false);
            if (action == AccessibilityNodeInfo.ACTION_LONG_CLICK) return app(id) && activate(id,true);
            if (action == AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS && selected != id) {
                announce(selected,AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED);
                selected = id;
                flow.seek(ids.get(id), false);
                announceScroll();
                announce(id,AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED);
            } else if (action == AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS && selected == id) {
                selected = NONE;
                announce(id,AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED);
            } else return false;
            invalidate();
            return true;
        }
    };
}
