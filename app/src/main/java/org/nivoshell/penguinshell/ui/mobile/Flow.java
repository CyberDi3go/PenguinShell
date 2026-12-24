// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

/**
 * Free discs in screen coordinates. All lengths are dp, time is in seconds.
 * A scene belongs to the UI thread. Only layout or membership changes allocate.
 */
public final class Flow {
    private static final float PI = (float) Math.PI;
    private static final float MAX_SPEED = 2600f;
    // dp/s² at full tilt. Keep throws, shake impulses and passive drift independent.
    private static final float GRAVITY = 2200f;
    private static final float MIN_IMPACT_SPEED = 70f;
    private static final float SUPPORT_SPEED = 38f;
    // Direct checks are cheap for a handful of icons. Cache separation for
    // mid-sized homes and build a spatial index for larger collections.
    private static final int MIN_SEPARATION_CACHE = 6;
    private static final int MIN_GRID_SIZE = 17;
    private static final float NEIGHBOR_SCALE = 1.24f;
    private static final int ALL_PAIRS = -1;

    public static final class Item {
        /** Center, diameter and clockwise angle in radians. */
        public float x, y, size, a;
        private final String id;
        private boolean contact, rebounding, moved;
        private float pulse, pulseX, pulseY;
        // Rim speed (radius times angular velocity) is in dp/s. Keep the
        // physical angular momentum independent of the readable icon angle.
        private float rim;

        /** Rubber skin of this disc. Drawn by the view, never read by a contact. */
        final Squash skin = new Squash();
        /** Uptime at which the view first showed this disc. 1 once it has finished growing. */
        long born;
        // Resting place in an arrangement and its velocity along an orbit.
        private float homeX, homeY, homeVx, homeVy, lane;
        private int ring;
        // Seconds away from home. A disc trapped behind others may pass over them.
        private float astray;
        private boolean ghost;

        // Where the roof found it, as a share of the screen. NaN if the finger has chosen another place.
        private float backX = Float.NaN, backY = Float.NaN;

        boolean isWidget() { return id.startsWith("@widget/"); }
        public float velocityX() { return vx; }
        public float velocityY() { return vy; }
        /** Impact envelope in [0, 1]. The direction points towards the contact. */
        public float impactStrength() { return pulse; }
        public float impactX() { return pulseX; }
        public float impactY() { return pulseY; }
        /** Rubber shape for a simple renderer: scale along and across an axis in radians. */
        public float squashAxis() { return skin.axis(); }
        public float squashAlong(float softness) { return Squash.along(skin.amount(softness)) * skin.shrink(); }
        public float squashAcross(float softness) { return Squash.across(skin.amount(softness)) * skin.shrink(); }

        private void flash(float strength, float nx, float ny) {
            if (strength < pulse) return;
            pulse = strength;
            pulseX = nx;
            pulseY = ny;
            skin.hit(still ? .62f * strength : strength, nx, ny);
        }

        private boolean still;

        private final float dx, dy, pace;
        private float vx, vy, startX, startY, oldX, oldY, gridX, gridY, sleepX, sleepY;

        private Item(String id, int index) {
            this.id = id;
            // Different headings even for a run of apps with similar package names.
            double phase = index * 2.39996323 + .51 + .0007 * (id.hashCode() & 1023);
            dx = (float) Math.cos(phase);
            dy = (float) Math.sin(phase);
            pace = 5.9f + 1.05f * (float) Math.cos(phase * 2.718);
        }
    }

    private Item[] items = new Item[0];
    private HashMap<String, Item> byId = new HashMap<>();
    private Item held;
    private float width = 432, height = 936, requestedSize = 46;
    // A roof that comes down to bring every disc within reach of the thumb. Share of the height.
    private float ceiling, ceilingGoal, ceilingSpeed;
    // Seconds left for the discs to go back to where the roof found them.
    private float homing;
    private boolean edgeToEdge;
    private float[] cutouts, obstacles;
    private int obstacleEnd;
    private float top, bottom, cameraBand;
    private float margin, spacing, maxSpeed, gravityScale;
    private float intensity = 1f, bounce = .86f, contactBounce = .88f;
    private boolean gravity, frozen, sleeping;
    private float tiltX, tiltY, stillTime;
    private int impulse;
    private float peakImpact;
    // The solver takes shorter steps while something is fast. The eye notices a low frame rate well before that.
    private boolean fast, visible;
    private boolean sweptPass;

    /** Free motion, a tidy grid held by springs, or lanes that circle the screen. */
    public static final int FREE = 0, ORDER = 1, ORBIT = 2;
    private int formation;
    // Orbiting falls back to the grid when the tracks have no room for every disc.
    private boolean arranged, orbiting;
    // Share of the diameter that a cornered disc gives up under the finger.
    private float softness;
    // Quiet motion: soft impacts, no wobble and a slower drift.
    private boolean calm;
    // Without physics every disc rests in its own seat and only the finger moves it.
    private boolean physics = true;
    // The seats after the user has placed a disc by hand. Null while they follow the list.
    private Item[] seats;
    private float overX, overY;
    private float peakX, peakY;
    // The held background finger pulls every disc. Waves travel outwards from a tap.
    private boolean magnet;
    private float magnetX, magnetY;
    private static final float WAVE_SPEED = 1150f, WAVE_REACH = 900f;
    private final float[] waveX = new float[3], waveY = new float[3];
    private final float[] waveR = new float[3], wavePower = new float[3];
    private int waves;
    private float laneSpeed;
    private int ringCount;
    private final float[] ringHalf = new float[MAX_RINGS], ringRun = new float[MAX_RINGS];
    private static final int MAX_RINGS = 6;

    // Uniform spatial index. A one-cell border removes edge checks in the inner loop.
    private int[] heads, next;
    // At most 16 bodies, one bit per earlier body in the same scene.
    private final int[] neighborMasks = new int[MIN_GRID_SIZE - 1];
    private int stride;
    private float invCell, skin2, neighbor2;
    private Item[] pairA, pairB;
    private int pairCount;
    // gridX/Y anchor the current neighbor masks or indexed pairs.
    // Layout, dragging and excess travel invalidate the active cache.
    private boolean stale;
    private float travelBound;

    public Item get(String id) { return byId.get(id); }

    public void sync(List<String> ids) {
        boolean same = ids.size() == items.length;
        for (int i = 0; same && i < items.length; i++) same = items[i].id.equals(ids.get(i));
        if (same) return;

        Item[] updated = new Item[ids.size()];
        HashMap<String, Item> index = new HashMap<>();
        int added = 0;
        for (int i = 0; i < updated.length; i++) {
            String id = ids.get(i);
            if (id == null || index.containsKey(id)) throw new IllegalArgumentException("Invalid item");
            Item item = byId.get(id);
            if (item == null) {
                item = new Item(id, i);
                item.still = calm;
                added++;
            }
            updated[i] = item;
            index.put(id, item);
        }
        items = updated;
        seats = null;
        byId = index;
        held = null;
        arriving = true;
        layout(added * 2 >= items.length);
        arriving = false;
    }

    public void resize(float w, float h) {
        if (!(w > 0) || !(h > 0) || !Float.isFinite(w) || !Float.isFinite(h)) return;
        if (width == w && height == h) return;
        if (river && width == w && spacing != 0) {
            // The keyboard comes and goes under the drawer. The stream only gains or loses rows.
            height = h;
            limitStream();
            wake();
            return;
        }
        boolean rotate = (width > height) != (w > h);
        for (Item item : items) {
            item.x *= w / width;
            if (!river) item.y *= h / height;
        }
        width = w;
        height = h;
        sight = h;
        held = null;
        layout(rotate);
    }

    /** Local dp rectangles (left, top, right, bottom). Keep the side and bottom
     * gutters. Only the hidden status bar exposes the physical top edge. */
    public void setTopEdge(boolean edgeToEdge, float[] cutouts) {
        if (!edgeToEdge || cutouts == null || cutouts.length < 4) cutouts = null;
        if (this.edgeToEdge == edgeToEdge && Arrays.equals(this.cutouts, cutouts)) return;
        this.edgeToEdge = edgeToEdge;
        this.cutouts = cutouts == null ? null : cutouts.clone();
        if (items.length == 0) return;
        fitTop(items[0].size);
        arrange();
        // An inset change must not reseed or resize a settled pile.
        wake();
        stale = true;
        boolean moved = false;
        for (Item p : items) {
            if (p.y >= top && p.y >= cameraBand) continue;
            float x = p.x, y = p.y;
            bounds(p);
            moved |= x != p.x || y != p.y;
        }
        if (moved) {
            resolve(24);
            peakImpact = 0;
            for (Item p : items) p.pulse = 0;
        }
    }

    private void fitTop(float diameter) {
        if (river) {
            // The stream has banks on its sides only. Its ends belong to the scroll.
            top = cameraBand = -OPEN;
            bottom = OPEN;
            obstacleEnd = 0;
            return;
        }
        float r = diameter * .5f;
        top = edgeToEdge ? r : margin;
        if (ceiling > 0) top = Math.max(top, ceiling * height + r);
        cameraBand = 0;
        obstacleEnd = 0;
        if (cutouts == null) return;
        if (obstacles == null || obstacles.length < cutouts.length) obstacles = new float[cutouts.length];
        for (int i = 0; i + 3 < cutouts.length; i += 4) {
            float l = cutouts[i], t = cutouts[i + 1], right = cutouts[i + 2], b = cutouts[i + 3];
            if (!Float.isFinite(l) || !Float.isFinite(t) || !Float.isFinite(right) || !Float.isFinite(b)) continue;
            l = Math.max(0, l);
            t = Math.max(0, t);
            right = Math.min(width, right);
            b = Math.min(height - margin - r, b);
            if (l >= right || t >= b) continue;
            obstacles[obstacleEnd++] = l;
            obstacles[obstacleEnd++] = t;
            obstacles[obstacleEnd++] = right;
            obstacles[obstacleEnd++] = b;
            cameraBand = Math.max(cameraBand, b + r);
        }
    }

    public void setSize(float diameterDp) {
        if (!Float.isFinite(diameterDp)) return;
        float value = clamp(diameterDp, 20, 100);
        if (requestedSize == value) return;
        requestedSize = value;
        layout(false);
    }

    /** Adjust future forces, preserving positions and momentum in flight. */
    public void setIntensity(float multiplier) {
        if (!Float.isFinite(multiplier)) return;
        intensity = clamp(multiplier, .6f, 1.4f);
        setBounce();
    }

    private void setBounce() {
        float soft = calm ? .8f : 1;
        bounce = (.86f + (intensity - 1) * .17f) * soft;
        contactBounce = (.88f + (intensity - 1) * .15f) * soft;
    }

    /** Elastic but short: a softer rebound, a wobble that dies after two swings and a slower drift. */
    public void setCalm(boolean enabled) {
        if (calm == enabled) return;
        calm = enabled;
        for (Item p : items) {
            p.still = enabled;
            p.skin.clear();
        }
        setBounce();
    }

    public void setGravity(boolean enabled) {
        if (enabled == gravity) return;
        gravity = enabled;
        peakImpact = 0;
        wake();
    }

    /** 0 keeps every disc rigid. 1 lets a cornered one lose about a third of its width. */
    public void setSoftness(float amount) {
        if (!Float.isFinite(amount)) return;
        amount = clamp(amount, 0, 1);
        if (softness == amount) return;
        softness = amount;
        for (Item p : items) p.skin.clear();
    }

    public void setFormation(int next) {
        if (next < FREE || next > ORBIT || next == formation) return;
        // A crowded orbit draws smaller discs than any other formation.
        boolean resized = formation == ORBIT || next == ORBIT;
        formation = next;
        for (Item p : items) { p.astray = 0; p.ghost = false; }
        if (resized) layout(false); else arrange();
        // Hundreds of discs would block each other on their way across a drawer.
        if (arranged && items.length > 80) settleInPlace();
        peakImpact = 0;
        wake();
    }

    private int shape() { return physics ? formation : ORDER; }

    /** Off: every disc travels to its own seat and stays there, without contacts, inertia or drift.
     * On again: each one goes back to where it was. */
    public void setPhysics(boolean enabled) {
        if (physics == enabled) return;
        boolean resized = !river && formation == ORBIT, free = !river && formation == FREE && !gravity;
        if (!enabled && free) for (Item p : items) {
            // Under the lowered roof they already know their place.
            if (ceilingGoal > 0 && !Float.isNaN(p.backX)) continue;
            p.backX = p.x / width;
            p.backY = p.y / height;
        }
        physics = enabled;
        magnet = false;
        waves = 0;
        stir = 0;
        peakImpact = 0;
        homing = 0;
        for (Item p : items) {
            p.vx = p.vy = p.rim = p.pulse = p.astray = 0;
            p.ghost = false;
            p.skin.clear();
        }
        if (river || resized) layout(false); else arrange();
        if (enabled && free && ceilingGoal == 0) homing = 2.2f;
        stale = true;
        wake();
    }

    public boolean hasPhysics() { return physics; }

    /** The identifiers in the order of their seats, or null while nobody has moved one. */
    public List<String> seating() {
        if (seats == null) return null;
        String[] ids = new String[seats.length];
        for (int i = 0; i < ids.length; i++) ids[i] = seats[i].id;
        return Arrays.asList(ids);
    }

    /** Give the held disc the seat under it. The ones in between move up. True if it changes. */
    private boolean takeSeat() {
        if (held == null || river || !arranged || orbiting) return false;
        Item[] now = seats != null ? seats : items;
        int from = 0, to = 0;
        float best = Float.POSITIVE_INFINITY;
        for (int i = 0; i < now.length; i++) {
            Item p = now[i];
            if (p == held) from = i;
            float dx = p.homeX - held.x, dy = p.homeY - held.y, d = dx*dx + dy*dy;
            if (d < best) { best = d; to = i; }
        }
        // Between two seats nothing changes yet.
        if (to == from || best > .30f * spacing * spacing) return false;
        if (seats == null) seats = items.clone();
        Item moving = seats[from];
        if (from < to) System.arraycopy(seats, from + 1, seats, from, to - from);
        else System.arraycopy(seats, to, seats, to + 1, from - to);
        seats[to] = moving;
        arrange();
        reseated = true;
        return true;
    }

    private boolean reseated;
    /** True once after the finger has moved a disc to another seat. */
    boolean consumeReseat() {
        boolean now = reseated;
        reseated = false;
        return now;
    }

    /** Every disc in its seat at once, for a scene without animations. */
    void rest() {
        if (physics || sleeping) return;
        if (ceiling != ceilingGoal) {
            ceiling = ceilingGoal;
            ceilingSpeed = 0;
            if (!river && items.length != 0) { fitTop(items[0].size); arrange(); }
        }
        for (Item p : items) if (p != held) {
            p.x = p.homeX;
            p.y = p.homeY;
            p.vx = p.vy = p.rim = p.a = p.pulse = 0;
        }
        fast = visible = false;
        sleeping = held == null;
    }

    /** Straight to its seat and still. The only motion left when physics are off. */
    private void stepStill(float dt) {
        fast = visible = false;
        if (sleeping) return;
        boolean busy = held != null;
        if (!river && ceiling != ceilingGoal) {
            moveCeiling(dt);
            busy = true;
        }
        if (river) gatherStream();
        int count = river ? near : items.length;
        int steps = Math.max(1, (int) Math.ceil(dt / .006f - .1f));
        float h = dt / steps;
        for (int i = 0; i < count; i++) {
            Item p = river ? stream[i] : items[i];
            p.a = p.rim = p.pulse = 0;
            if (p == held) continue;
            for (int s = 0; s < steps; s++) {
                p.vx += (290 * (p.homeX - p.x) - 34 * p.vx) * h;
                p.vy += (290 * (p.homeY - p.y) - 34 * p.vy) * h;
                p.x += p.vx * h;
                p.y += p.vy * h;
            }
            float dx = p.homeX - p.x, dy = p.homeY - p.y;
            if (dx*dx + dy*dy < .06f && p.vx*p.vx + p.vy*p.vy < 25) {
                p.x = p.homeX;
                p.y = p.homeY;
                p.vx = p.vy = 0;
            } else busy = true;
        }
        fast = busy;
        if (!busy && sight == height) sleeping = true;
    }

    /** False while the discs move freely. */
    public boolean isArranged() { return arranged; }
    /** True while the discs keep turning on their rings. */
    boolean isOrbiting() { return orbiting; }

    /** Pull every free disc towards the finger, in dp. */
    public void attract(float x, float y) {
        if (!physics || !Float.isFinite(x) || !Float.isFinite(y)) return;
        magnetX = x;
        magnetY = y;
        magnet = true;
        wake();
    }

    public void stopAttracting() {
        if (magnet) wake();
        magnet = false;
    }

    /** Lower the roof to this share of the height, or raise it with 0. It never takes the room that
     * the discs need. True if anything changes. */
    public boolean setCeiling(float share) {
        if (river || !Float.isFinite(share)) return false;
        float need = items.length * spacing * spacing * 1.32f / Math.max(1, width - 2 * margin + spacing) + spacing;
        float goal = clamp(share, 0, Math.max(0, 1 - need / height));
        if (goal < .06f) goal = 0;
        if (goal == ceilingGoal) return false;
        boolean free = !arranged && !gravity && physics;
        if (goal > 0 && ceilingGoal == 0 && homing <= 0) for (Item p : items) {
            p.backX = free ? p.x / width : Float.NaN;
            p.backY = free ? p.y / height : Float.NaN;
        }
        homing = goal == 0 && free ? 2.2f : 0;
        ceilingGoal = goal;
        wake();
        return true;
    }

    /** Once the roof is up again, each disc returns to its own place on a loose spring. */
    private void goBack(float dt) {
        homing -= dt;
        boolean far = false;
        float hold = (float) Math.exp(-7.5f * dt);
        for (Item p : items) {
            if (p == held || Float.isNaN(p.backX)) continue;
            float dx = p.backX * width - p.x, dy = p.backY * height - p.y;
            if (dx*dx + dy*dy > 9) far = true;
            p.vx = (p.vx + 34 * dx * dt) * hold;
            p.vy = (p.vy + 34 * dy * dt) * hold;
        }
        if (!far || arranged || gravity) homing = 0;
        stillTime = -.28f;
    }

    /** The roof is a body too: it falls, lands softly and carries down the discs under it. */
    private void moveCeiling(float dt) {
        float before = ceiling;
        int steps = Math.max(1, (int) Math.ceil(dt / .008f));
        float h = dt / steps;
        for (int i = 0; i < steps; i++) {
            ceilingSpeed += (150 * (ceilingGoal - ceiling) - 24.5f * ceilingSpeed) * h;
            ceiling += ceilingSpeed * h;
        }
        if (Math.abs(ceilingGoal - ceiling) < .0008f && Math.abs(ceilingSpeed) < .01f) {
            ceiling = ceilingGoal;
            ceilingSpeed = 0;
        }
        fitTop(items[0].size);
        arrange();
        if (ceiling > before && physics) {
            float fall = ceilingSpeed * height;
            for (Item p : items) if (p != held && p.y < top && p.vy < fall) p.vy = fall;
        }
        stillTime = -.28f;
    }

    /** A push for the whole scene, in dp per second. A held disc stays with the finger. */
    public void shove(float vx, float vy) {
        if (frozen || river || !physics || !Float.isFinite(vx) || !Float.isFinite(vy)) return;
        float speed = (float) Math.sqrt(vx*vx + vy*vy);
        if (speed < 8) return;
        float share = Math.min(1, (calm ? 260 : 420) / speed) * intensity;
        for (Item p : items) {
            if (p == held) continue;
            // Not all at once: each one has its own weight.
            float own = share * (.78f + .22f * p.dx);
            p.vx += vx * own;
            p.vy += vy * own;
            limitSpeed(p, maxSpeed);
        }
        wake();
    }

    /** Push each disc when the front reaches it, so the screen reacts outwards. */
    public void wave(float x, float y, float speed) {
        if (frozen || !physics || !(speed > 0) || !Float.isFinite(speed) || !Float.isFinite(x) || !Float.isFinite(y)) return;
        int slot = waves < waveX.length ? waves++ : waves - 1;
        waveX[slot] = x;
        waveY[slot] = y;
        waveR[slot] = 0;
        wavePower[slot] = Math.min(speed, MAX_SPEED);
        wake();
    }

    int waveCount() { return waves; }
    float waveX(int i) { return waveX[i]; }
    float waveY(int i) { return waveY[i]; }
    float waveRadius(int i) { return waveR[i]; }
    /** 1 at the origin, 0 where the front disappears. */
    float waveFade(int i) { return Math.max(0, 1 - waveR[i] / WAVE_REACH) * Math.min(1, wavePower[i] / 420); }

    private void spreadWaves(float dt) {
        int keep = 0;
        for (int i = 0; i < waves; i++) {
            float before = waveR[i], after = before + WAVE_SPEED * dt;
            for (Item p : items) {
                if (p == held) continue;
                float dx = p.x - waveX[i], dy = p.y - waveY[i];
                float d = (float) Math.sqrt(dx*dx + dy*dy);
                if (d >= after || (d < before && before > 0)) continue;
                float push = wavePower[i] * intensity * (float) Math.exp(-d / 230);
                if (d < 1) { dx = p.dx; dy = p.dy; d = 1; }
                p.vx += push * dx / d;
                p.vy += push * dy / d;
                limitSpeed(p, maxSpeed);
                p.skin.hit((calm ? .62f : 1) * Math.min(1, push / 700), dx / d, dy / d);
            }
            if (after >= WAVE_REACH) continue;
            waveX[keep] = waveX[i];
            waveY[keep] = waveY[i];
            wavePower[keep] = wavePower[i];
            waveR[keep++] = after;
        }
        waves = keep;
    }

    /** A cosmetic wobble, for example on the icon the user has just come back to. */
    void wobble(String id, float strength) {
        Item p = byId.get(id);
        if (p == null || frozen || !physics) return;
        p.skin.hit(clamp(calm ? .8f * strength : strength, 0, 1), 0, 1);
        wake();
    }

    private void settleInPlace() {
        for (Item p : items) {
            p.x = p.homeX;
            p.y = p.homeY;
            p.vx = p.vy = p.rim = 0;
        }
        stale = true;
    }

    /** Assign a resting place to each disc. Never moves a disc by itself. */
    private void arrange() {
        if (river) return;
        arranged = orbiting = false;
        int n = items.length;
        if (n == 0 || shape() == FREE || spacing == 0) return;
        float roof = Math.max(top, cameraBand);
        float floor = height - margin;
        if (shape() == ORBIT && arrangeOrbit(n, roof, floor)) {
            arranged = orbiting = true;
            return;
        }
        float pad = margin - items[0].size * .5f;
        float w = width - 2 * pad, h = Math.max(1, floor - roof);
        // A compact block of roughly square proportions for a few favourites.
        // Add columns until every row fits, up to the full width of a drawer.
        int widest = Math.max(1, (int) (w / (spacing * 1.06f)));
        int cols = Math.max(1, Math.min(widest, (int) Math.ceil(Math.sqrt(n) * (w > h ? 1.4 : 1))));
        while (cols < widest && ((n + cols - 1) / cols - 1) * spacing * 1.04f > h) cols++;
        int rows = (n + cols - 1) / cols;
        float rowStep = rows == 1 ? 0 : Math.min(h / (rows - 1), spacing * 1.34f);
        float colStep = Math.min(w / cols, spacing * 1.34f);
        float y0 = (roof + floor) * .5f - rowStep * (rows - 1) * .5f;
        for (int i = 0; i < n; i++) {
            Item p = seats != null ? seats[i] : items[i];
            int row = i / cols, inRow = Math.min(cols, n - row * cols);
            p.homeX = width * .5f + (i % cols - (inRow - 1) * .5f) * colStep;
            p.homeY = y0 + row * rowStep;
            p.homeVx = p.homeVy = 0;
        }
        arranged = true;
    }

    /** Concentric tracks with round ends. Equal gaps along the path keep the
     * discs apart on tall screens, where a plain ellipse would bunch them up. */
    private boolean arrangeOrbit(int n, float roof, float floor) {
        float a = Math.min(width * .5f - margin, (floor - roof) * .5f);
        float b = Math.max(width * .5f - margin, (floor - roof) * .5f);
        float gap = spacing * 1.03f;
        int capacity = 0;
        float total = 0;
        ringCount = 0;
        for (int k = 0; k < MAX_RINGS && capacity * .82f < n; k++) {
            float half = a - k * gap;
            if (half < spacing * .62f) break;
            ringHalf[k] = half;
            ringRun[k] = b - a;
            float length = trackLength(k);
            capacity += (int) (length / slot(half));
            total += length;
            ringCount++;
        }
        if (capacity < n) return false;
        int next = 0;
        float walked = 0;
        for (int k = 0; k < ringCount; k++) {
            walked += trackLength(k);
            int end = k == ringCount - 1 ? n : Math.min(n, Math.round(n * walked / total));
            int count = Math.min(end - next, (int) (trackLength(k) / slot(ringHalf[k])));
            if (k == ringCount - 1 && count < end - next) return false;
            for (int i = 0; i < count; i++) {
                Item p = items[next++];
                p.ring = k;
                p.lane = trackLength(k) * i / count;
            }
        }
        laneSpeed = 0;
        orbit(0);
        return next == n;
    }

    /** Path length per disc. A tight turn needs a longer arc for the same gap. */
    private float slot(float half) {
        return 2 * half * (float) Math.asin(Math.min(1, .54f * spacing / half));
    }

    private float trackLength(int k) { return 2 * PI * ringHalf[k] + 4 * ringRun[k]; }

    /** Advance the moving resting places. Neighbouring tracks turn opposite ways. */
    private void orbit(float dt) {
        float roof = Math.max(top, cameraBand);
        float cx = width * .5f, cy = (roof + height - margin) * .5f;
        boolean tall = height - margin - roof >= width - 2 * margin;
        laneSpeed += (12f * intensity - laneSpeed) * Math.min(1, dt * 1.5f);
        for (Item p : items) {
            float r = ringHalf[p.ring], run = ringRun[p.ring], length = trackLength(p.ring);
            float dir = (p.ring & 1) == 0 ? 1 : -1;
            float speed = dir * laneSpeed * (1 + .28f * p.ring);
            float s = (p.lane + speed * dt) % length;
            if (s < 0) s += length;
            p.lane = s;
            // Along: distance on the long axis. Across: on the short one.
            float along, across, tAlong, tAcross, arc = PI * r;
            if (s < 2 * run) {
                along = s - run; across = r; tAlong = 1; tAcross = 0;
            } else if (s < 2 * run + arc) {
                float t = (s - 2 * run) / r;
                float sin = (float) Math.sin(t), cos = (float) Math.cos(t);
                along = run + r * sin; across = r * cos; tAlong = cos; tAcross = -sin;
            } else if (s < 4 * run + arc) {
                along = run - (s - 2 * run - arc); across = -r; tAlong = -1; tAcross = 0;
            } else {
                float t = (s - 4 * run - arc) / r;
                float sin = (float) Math.sin(t), cos = (float) Math.cos(t);
                along = -run - r * sin; across = -r * cos; tAlong = -cos; tAcross = sin;
            }
            p.homeX = cx + (tall ? across : along);
            p.homeY = cy + (tall ? along : across);
            p.homeVx = speed * (tall ? tAcross : tAlong);
            p.homeVy = speed * (tall ? tAlong : tAcross);
        }
    }

    /** Stop a preview without disturbing the current layout. A grab or impact
     * wakes a settled pile. Drift resumes gently from rest on the next step. */
    public void resetMotion() {
        held = null;
        peakImpact = 0;
        fast = false;
        for (Item p : items) p.vx = p.vy = p.rim = p.pulse = 0;
        wake();
    }

    /** Preserve a touch gutter for small targets. On larger bubbles leave
     * only a thin gap for the halo, so contact reads as a real collision. */
    public static float pitch(float diameter) {
        return diameter * (1f + clamp(.16f - (diameter - 46f) * .0045f, .05f, .16f));
    }

    /** A fresh sensor subscription is an orientation sample, never a shove. */
    void rebaseTilt(float tx, float ty) {
        if (!Float.isFinite(tx) || !Float.isFinite(ty)) return;
        peakImpact = 0;
        for (Item p : items) p.pulse = 0;
        // A delayed accelerometer event can rebase an otherwise stationary
        // phone. Keep the last sleeping pose as the reference so several tiny
        // changes can still add up to a real turn.
        if (sleeping && (!gravity || sameSlope(tx, ty))) return;
        tiltX = clamp(tx, -1, 1);
        tiltY = clamp(ty, -1, 1);
        wake();
    }

    boolean sameSlope(float tx, float ty) {
        float dx = tx - tiltX, dy = ty - tiltY;
        boolean samePlane = (tx == 0 && ty == 0) == (tiltX == 0 && tiltY == 0);
        // A crowded pile magnifies small changes in the contact normals.
        // Compare with the fixed resting slope, not the preceding sample,
        // so gradual turns still wake it. A flat-to-tilted change is immediate.
        float threshold = items.length > 40 ? .024f : .012f;
        return samePlane && dx*dx + dy*dy < threshold * threshold;
    }

    public boolean isSleeping() { return sleeping; }

    /** Last integrated frame. Does not scan the drawer from the renderer. */
    public boolean hasFastMotion() { return (fast || visible) && !sleeping && !frozen; }

    /** Strongest normal approach speed in dp/s since the last read. Drain once
     * per displayed frame, including when feedback is off. A drag and all its
     * solver passes share one peak with the following step. */
    public float consumeImpact() {
        float speed = peakImpact;
        peakImpact = 0;
        return speed;
    }

    /** Where the strongest impact of the last frame touched, in dp. */
    float impactPointX() { return peakX; }
    float impactPointY() { return peakY; }

    private void impact(Item a, Item b, float speed, float nx, float ny) {
        if (speed < MIN_IMPACT_SPEED || frozen) return;
        if (speed > peakImpact) {
            peakImpact = speed;
            peakX = a.x + nx * a.size * .5f;
            peakY = a.y + ny * a.size * .5f;
        }
        // Gentle drift and static contact pressure have no visual response.
        float strength = Math.min(1, (speed - MIN_IMPACT_SPEED) / (speed + 220) * 1.22f);
        a.flash(strength, nx, ny);
        if (b != null) b.flash(strength, -nx, -ny);
    }

    private void wake() {
        sleeping = false;
        // Allow a slight tilt to build enough momentum before testing for rest.
        stillTime = -.28f;
    }

    /** Fit the initial positions and diameters. No body is tied to a cell. */
    private void layout(boolean reset) {
        wake();
        fast = false;
        int n = items.length;
        if (river && n != 0) {
            layoutRiver(reset);
            return;
        }
        if (n == 0) {
            peakImpact = 0;
            heads = next = null;
            pairA = pairB = null;
            pairCount = ALL_PAIRS;
            arranged = false;
            return;
        }
        float pad = Math.min(9, Math.min(width, height) * .04f);
        float w = width - 2 * pad, h = height - 2 * pad;
        int cols = 1;
        float best = 0;
        for (int c = 1; c <= n; c++) {
            int rows = (n + c - 1) / c;
            float cell = Math.min(w / c, h / rows);
            // Avoid a single file of controls on long phone displays.
            float score = cell;
            if (n >= 4 && (c == 1 || rows == 1) && cell > 2 * requestedSize) score *= .65f;
            if (score > best) {
                cols = c;
                best = score;
            }
        }
        int rows = (n + cols - 1) / cols;
        float rowHeight = h / rows;
        float size = Math.min(requestedSize, .76f * Math.min(w / cols, rowHeight));
        fitTo(size, pad);
        if (shape() == ORBIT) {
            float smaller = size;
            while (!arrangeOrbit(n, Math.max(top, cameraBand), height - margin) && smaller > .6f * size) {
                smaller *= .95f;
                fitTo(smaller, pad);
            }
            // Too many for any ring. The grid that replaces it uses the full size.
            if (arrangeOrbit(n, Math.max(top, cameraBand), height - margin)) size = smaller;
            else fitTo(size, pad);
        }
        maxSpeed = Math.min(MAX_SPEED, 94f * spacing);
        gravityScale = GRAVITY * Math.min(1, (float) Math.sqrt(size / 36));
        for (int i = 0; i < n; i++) {
            Item p = items[i];
            if (reset || p.size == 0) {
                int row = i / cols;
                float colWidth = w / Math.min(cols, n - row * cols);
                p.x = pad + (i % cols + .5f) * colWidth + .34f * (colWidth - spacing) * p.dx;
                p.y = pad + (row + .5f) * rowHeight + .34f * (rowHeight - spacing) * p.dy;
                p.vx = gravity ? 0 : p.dx * p.pace;
                p.vy = gravity ? 0 : p.dy * p.pace;
                p.rim = 0;
            }
            p.size = size;
            bounds(p);
        }
        arrange();
        if (!physics) {
            configureContacts(n);
            if (reset) settleInPlace();
            peakImpact = 0;
            return;
        }
        if (reset && arranged && !gravity) settleInPlace();
        configureContacts(n);
        // Keep existing centers across pin edits and small size changes. A large
        // change can compress an entire pile into one corner, so reseed if needed.
        if (reset) {
            if (obstacleEnd != 0) resolve(24);
        } else if (resolve(16) > .10f * spacing) layout(true);
        peakImpact = 0;  // Fitting or resizing the scene is silent.
        for (Item p : items) p.pulse = 0;
    }

    /** The small-scene cache and the indexed drawer share one safety band. */
    private void fitTo(float size, float pad) {
        margin = pad + size * .5f;
        bottom = height - margin;
        fitTop(size);
        spacing = pitch(size);
    }

    private void configureContacts(int n) {
        float neighbor = spacing * NEIGHBOR_SCALE;
        neighbor2 = neighbor * neighbor;
        float skin = (neighbor - spacing) * .499f;
        skin2 = skin * skin;
        stale = true;
        if (n >= MIN_GRID_SIZE) {
            float cell = Math.max(neighbor, (float) Math.sqrt(width * height / (3f * n)));
            cell = Math.max(cell, Math.max(width, height) / (2 * n));
            invCell = 1 / cell;
            stride = (int) (width * invCell) + 3;
            int cells = stride * ((int) (height * invCell) + 3);
            if (heads == null || heads.length < cells) heads = new int[cells];
            if (next == null || next.length < n) {
                next = new int[n];
                pairA = new Item[8 * n];
                pairB = new Item[8 * n];
            } else {
                Arrays.fill(pairA, null);
                Arrays.fill(pairB, null);
            }
        } else {
            heads = next = null;
            pairA = pairB = null;
            pairCount = ALL_PAIRS;
        }
    }

    private static float clamp(float value, float lo, float hi) {
        return Math.max(lo, Math.min(hi, value));
    }

    /** A grabbed disc can push its neighbors while the others keep moving. */
    public void grab(String id) {
        held = byId.get(id);
        if (held != null) held.backX = held.backY = Float.NaN;
        if (held == null) return;
        held.astray = 0;
        held.ghost = false;
        held.vx = held.vy = held.rim = 0;
        overX = overY = 0;
        wake();
    }

    public void drag(float x, float y) { drag(x, y, 1f / 60); }

    /** Elapsed time is measured between touch samples. */
    public void drag(float x, float y, float elapsedSeconds) {
        if (held == null || !Float.isFinite(x) || !Float.isFinite(y)) return;
        overX = x - clamp(x, margin, width - margin);
        overY = y - clamp(y, top, bottom);
        x = clamp(x, margin, width - margin);
        y = clamp(y, top, bottom);
        float dx = x - held.x, dy = y - held.y;
        if (dx == 0 && dy == 0) return;
        if (!physics) {
            held.x = x;
            held.y = y;
            takeSeat();
            return;
        }
        // Sweep across coalesced samples to detect contacts along the entire path.
        int slices = Math.min(64, (int) (Math.sqrt(dx*dx + dy*dy) / (.45f * spacing)) + 1);
        float dt = Float.isFinite(elapsedSeconds)
                ? clamp(elapsedSeconds, 1f / 240, .1f) : 1f / 60;
        float gain = .6f * intensity / dt;
        held.vx = dx * gain;
        held.vy = dy * gain;
        limitSpeed(held, Math.min(850 * intensity, maxSpeed));
        // A sweep is clamped before integration, so it never reaches the usual
        // bounce path. Only movement into the edge contributes to the peak.
        if (x == margin || x == width - margin) impact(held, null, Math.abs(held.vx), dx < 0 ? -1 : 1, 0);
        if (y == top || y == bottom) impact(held, null, Math.abs(held.vy), 0, dy < 0 ? -1 : 1);
        float startX = held.x, startY = held.y;
        boolean hitCamera = false;
        for (int s = 1; s <= slices; s++) {
            if (hitCamera) {
                held.x = startX + dx * ((float) s / slices);
                held.y = startY + dy * ((float) s / slices);
            } else {
                held.x += dx / slices;
                held.y += dy / slices;
            }
            if (held.y < cameraBand) hitCamera |= camera(held, 0, !hitCamera);
            for (Item p : items) if (p != held) collide(held, p, spacing);
        }
        for (Item p : items) bounds(p);
        if (!hitCamera) {
            held.x = x;
            held.y = y;
        }
        stale = true;
        held.vx = held.vy = 0;
        resolve(5);
    }

    /** Use the release velocity from VelocityTracker converted to dp/s, or zero to cancel. */
    public void release(float vx, float vy) { release(vx, vy, 0, 0); }

    /** Offset from the original center to the grab point, in dp. A straight
     * central throw has no spin. An off-center throw carries angular momentum. */
    public void release(float vx, float vy, float offsetX, float offsetY) {
        if (held == null) return;
        if (!physics) vx = vy = 0;
        // In order, an icon that is put down stays there. One that is thrown comes back.
        else if (!gravity && Float.isFinite(vx) && Float.isFinite(vy) && vx*vx + vy*vy < 150 * 150) takeSeat();
        float gain = 1f + .7f * (intensity - 1);
        held.vx = Float.isFinite(vx) ? gain * clamp(vx, -2 * MAX_SPEED, 2 * MAX_SPEED) : 0;
        held.vy = Float.isFinite(vy) ? gain * clamp(vy, -2 * MAX_SPEED, 2 * MAX_SPEED) : 0;
        limitSpeed(held, maxSpeed);
        held.rim = 0;
        if (Float.isFinite(offsetX) && Float.isFinite(offsetY)) {
            float x = clamp(offsetX / held.size, -.5f, .5f);
            float y = clamp(offsetY / held.size, -.5f, .5f);
            held.rim = clamp(.45f * (x * held.vy - y * held.vx), -2 * held.size, 2 * held.size);
        }
        fast = held.vx * held.vx + held.vy * held.vy > 90 * 90 || fast;
        overX = overY = 0;
        held = null;
        wake();
    }

    /** Instantaneous momentum in dp/s. Modest spread preserves the impact direction. */
    public void kick(float x, float y) {
        if (frozen || !physics || !Float.isFinite(x) || !Float.isFinite(y)) return;
        x = clamp(x, -MAX_SPEED, MAX_SPEED);
        y = clamp(y, -MAX_SPEED, MAX_SPEED);
        if (x*x + y*y < 1) return;
        wake();
        // Impacts into a resting pile are cushioned by the layers of discs.
        float strength = Math.min(maxSpeed, 30 * spacing);
        if (gravity && x * tiltX + y * tiltY > 0) strength *= .65f;
        x *= intensity;
        y *= intensity;
        // Variations stay attached to each body. Flipping the spread
        // every stroke adds an artificial sideways drift during a shake.
        // The stream has no floor to hit. Different weights make its discs meet each other.
        float uneven = river ? .42f : .055f, stray = river ? .34f : .075f;
        stir = 1;
        for (Item p : items) {
            if (p == held) continue;
            float power = .985f + uneven * p.dx;
            float spread = stray * p.dy;
            p.vx += power * x - spread * y;
            p.vy += power * y + spread * x;
            p.rim += p.size * clamp((p.dy * x - p.dx * y) * .0008f, -1.5f, 1.5f);
            limitSpeed(p, strength);
        }
    }

    /** For a face-on bump use the center of the movable discs. Opposite
     * displacements cancel, so an impact normal to the screen has no Y bias. */
    public void kickNormal(float speed) {
        if (frozen || !physics || !(speed > 0) || !Float.isFinite(speed)) return;
        int count = items.length - (held == null ? 0 : 1);
        if (count < 1) return;
        wake();
        stir = 1;
        float cx = 0, cy = 0;
        for (Item p : items) {
            if (p == held) continue;
            cx += p.x;
            cy += p.y;
        }
        cx /= count;
        cy /= count;
        float far2 = 1;
        for (Item p : items) {
            if (p == held) continue;
            float x = p.x - cx, y = p.y - cy;
            far2 = Math.max(far2, x*x + y*y);
        }
        float scale = Math.min(speed * intensity, Math.min(maxSpeed, 30 * spacing))
                / (float) Math.sqrt(far2);
        float twist = (++impulse & 1) == 0 ? .14f : -.14f;
        for (Item p : items) {
            if (p == held) continue;
            float x = count == 1 ? p.dx : p.x - cx;
            float y = count == 1 ? p.dy : p.y - cy;
            p.vx += scale * (x - twist * y);
            p.vy += scale * (y + twist * x);
            p.rim += twist * 3 * p.size;
            limitSpeed(p, maxSpeed);
        }
    }

    /** Momentum left by the phone as it moves, in dp/s. Too light to wake a scene at rest. */
    public void push(float vx, float vy) {
        if (frozen || !physics || sleeping || !Float.isFinite(vx) || !Float.isFinite(vy)) return;
        vx *= intensity;
        vy *= intensity;
        for (int i = 0, n = river ? near : items.length; i < n; i++) {
            Item p = river ? stream[i] : items[i];
            if (p == held) continue;
            // Heavier ones lag a little.
            float own = 1 + .16f * p.dy;
            p.vx += vx * own;
            p.vy += vy * own;
        }
    }

    // How stirred up the stream is after a shake, from 1 to 0. It swings more freely meanwhile.
    private float stir;

    private static void limitSpeed(Item p, float cap) {
        float speed2 = p.vx*p.vx + p.vy*p.vy;
        if (speed2 <= cap * cap) return;
        float scale = cap / (float) Math.sqrt(speed2);
        p.vx *= scale;
        p.vy *= scale;
    }

    /**
     * Normalized display tilt, positive right and down. A change of orientation
     * is not a shove. Only the gravity mode follows the projected slope.
     * Both modes receive discrete linear impulses from TiltInput via kick().
     */
    public void step(float dt, float time, float tx, float ty, boolean frozen) {
        if (frozen) {
            peakImpact = 0;
            fast = false;
            // impact() cannot start a pulse while frozen. Repeated draws
            // of a paused or accessible scene need no walk over the drawer.
            if (!this.frozen) {
                for (Item p : items) p.pulse = 0;
            }
            this.frozen = true;
            return;
        }
        this.frozen = false;
        if (!(dt >= 1e-6f) || !Float.isFinite(time) || items.length == 0) return;
        dt = Math.min(.1f, dt);
        if (!physics) {
            stepStill(dt);
            return;
        }
        if (river) {
            stepRiver(dt, time, Float.isFinite(tx) ? clamp(tx, -1, 1) : 0);
            return;
        }
        tx = Float.isFinite(tx) ? clamp(tx, -1, 1) : 0;
        ty = Float.isFinite(ty) ? clamp(ty, -1, 1) : 0;
        // Only the gravity mode follows the slope. A tidy grid can rest at any angle.
        if (arranged && !gravity) tx = ty = 0;
        if (sleeping) {
            if (sameSlope(tx, ty) || !gravity) return;
            wake();
        }
        if (gravity && items.length > 40 && sameSlope(tx, ty)) {
            // Keep the force constant between meaningful sensor changes.
            tx = tiltX;
            ty = tiltY;
        }
        tiltX = tx;
        tiltY = ty;

        if (ceiling != ceilingGoal) moveCeiling(dt);
        if (homing > 0) goBack(dt);
        if (waves != 0) spreadWaves(dt);
        if (orbiting) orbit(dt);
        float peak2 = 0;
        float fade = (float) Math.exp(-16 * dt);
        for (Item p : items) {
            p.startX = p.x;
            p.startY = p.y;
            if (p.pulse > 0) p.pulse = p.pulse > .012f ? p.pulse * fade : 0;
            float speed2 = p.vx*p.vx + p.vy*p.vy;
            if (p != held && speed2 > peak2) peak2 = speed2;
        }

        boolean spring = arranged && !gravity && !magnet;
        float brisk = magnet || waves != 0 ? 12 : !spring ? 90 : orbiting ? 45 : 9;
        fast = peak2 > brisk * brisk;
        visible = peak2 > 42 * 42;
        // TiltInput supplies the projection of gravity into screen coordinates.
        // Never add a constant screen-down force. Flat phones have no slope.
        float force = gravity ? gravityScale * intensity : 0;
        float ax = force * tx, ay = force * ty;
        float slope = (float) Math.sqrt(ax*ax + ay*ay);
        float peak = (float) Math.sqrt(peak2) + dt * slope;
        // A compressed drawer needs smaller gravity steps to dissipate
        // contact jitter and sleep. A slow drift only needs one solve.
        // Allow millisecond clock rounding near an exact display period,
        // without relaxing the limit on travel through another disc.
        int cadence = gravity ? (items.length > 40 ? 120 : 90) : fast ? 30 : 15;
        int timeSlices = (int) Math.ceil(dt * cadence - .12f);
        int motionSlices = (int) Math.ceil(dt * peak / (.4f * spacing));
        // The springs of an arrangement and the finger's pull are stiffer than drift.
        if (spring || magnet) timeSlices = Math.max(timeSlices, (int) Math.ceil(dt * 60 - .12f));
        int slices = Math.min(24, Math.max(1, Math.max(timeSlices, motionSlices)));
        float h = dt / slices;
        // Two waves at different rates keep the slow current from tracing one
        // repeating path. Compute them once per frame, even for large drawers.
        float sx = gravity ? 0 : (float) (.72 * Math.sin(.43f * time) + .40 * Math.sin(.81f * time));
        float sy = gravity ? 0 : (float) (.72 * Math.cos(.43f * time) + .40 * Math.cos(.77f * time));
        float damping = gravity ? (slope == 0 ? 1.65f : .74f) : 1.92f;
        float retain = (float) Math.exp(-damping * h);
        float gain = (1 - retain) / damping;
        float rimRetention = (float) Math.exp(-(gravity ? 1.6f : 3.8f) * h);
        boolean swept = peak * h > spacing * .035f;
        float maxTravel = peak * h * 2;
        travelBound = spacing * spacing + maxTravel * maxTravel;

        for (int s = 0; s < slices; s++) {
            for (Item p : items) {
                if (p == held) continue;
                float vx = p.vx, vy = p.vy;
                p.contact = p.rebounding = false;
                p.oldX = p.x;
                p.oldY = p.y;
                p.rim *= rimRetention;
                if (gravity) {
                    p.vx = vx * retain + ax * gain;
                    p.vy = vy * retain + ay * gain;
                } else if (spring) {
                    spring(p, h, spacing);
                } else {
                    drift(p, h, retain, p.dx * sx + p.dy * sy, p.dx * sy - p.dy * sx);
                }
                if (magnet) pull(p, h);
                limitSpeed(p, maxSpeed);
                p.x += h * .5f * (vx + p.vx);
                p.y += h * .5f * (vy + p.vy);
                if (p.x < margin || p.x > width - margin || p.y < top || p.y > bottom) {
                    bounceAtEdges(p, h);
                }
                if (p.y < cameraBand) camera(p, h, false);
                checkDisplacement(p);
            }
            sweptPass = swept;
            // Solve ordinary contacts cheaply. A throw into a packed drawer
            // gets extra passes before pressure can build up over substeps.
            float overlap = resolve(gravity && items.length <= 40 ? 5 : 3);
            if (overlap > spacing * .13f) overlap = resolve(4);
            // A whole drawer driven into the exposed edge can compress
            // faster than a final projection can unstack it at low refresh.
            if (edgeToEdge && overlap > spacing * .16f && items.length > 200 && s + 1 < slices) {
                resolve(12, spacing * .94f);
            }
            if (s == slices - 1 && overlap > Math.min(spacing * .09f, .65f * (spacing - items[0].size))) {
                relievePressure();
            }
            if (gravity) supportStack(h);
        }
        finish(dt);
        if (softness > 0) deform(dt);
    }

    // ---- The drawer: one continuous stream of live discs under the finger ----

    private static final float OPEN = 1e6f;
    private boolean river, touching;
    // How far the stream has moved up, its limit and the speed of the content, in dp.
    private float scroll, reach, run, goal = Float.NaN;
    private float rowStep, length, touchX, touchY;
    private int across;
    // Rows for reading at ease, or closer together while the keyboard takes half of the screen.
    private boolean dense, arriving;
    private float openAt, denseAt, anchorY;
    private Item anchor;
    // Lower end of what is in sight. It follows the height of the view without a jump.
    private float sight = 936;
    // Discs on the screen or about to enter it. Only these are simulated.
    private Item[] stream = new Item[0];
    private int near;

    /** Loose staggered rows that scroll without an end wall. Every disc floats
     * around its own place, so it can drift, yield and bump, and is still easy to find. */
    public void setRiver(boolean enabled) {
        if (river == enabled) return;
        river = enabled;
        scroll = run = 0;
        goal = Float.NaN;
        touching = false;
        arranged = orbiting = false;
        for (Item p : items) { p.astray = 0; p.ghost = false; }
        layout(true);
    }

    public boolean isRiver() { return river; }

    private void layoutRiver(boolean reset) {
        float pad = Math.min(9, width * .04f);
        float size = Math.min(dense ? Math.min(requestedSize, 52) : requestedSize, (width - 2 * pad) * .26f);
        fitTo(size, pad);
        maxSpeed = Math.min(MAX_SPEED, 94f * spacing);
        heads = next = null;
        pairA = pairB = null;
        pairCount = ALL_PAIRS;
        int n = items.length;
        if (stream.length < n) stream = new Item[n];
        else Arrays.fill(stream, null);
        near = 0;
        float room = width - 2 * pad;
        across = Math.max(2, (int) (room / (size + (dense ? 14 : 20))));
        float step = room / across;
        rowStep = dense ? Math.max(size + 20, step) : Math.max(size + 36, step * 1.1f);
        float first = size * .5f + 12;
        // Without physics the rows form a plain grid.
        int stagger = physics ? 1 : 0;
        int rows = 0;
        for (int i = 0, column = 0; i < n; i++) {
            int inRow = across - (rows & stagger);
            Item p = items[i];
            p.homeX = pad + (column + .5f + .5f * (rows & stagger)) * step;
            p.homeY = first + rows * rowStep;
            p.homeVx = p.homeVy = 0;
            if (++column == inRow || i == n - 1) { column = 0; rows++; }
        }
        length = first + (rows - 1) * rowStep + size * .5f + 28;
        run = 0;
        goal = Float.NaN;
        limitStream();
        if (anchor != null) scroll = anchor.homeY - anchorY;
        anchor = null;
        scroll = clamp(scroll, 0, reach);
        if (reset) sight = height;
        float end = Math.max(height, sight) + size;
        arranged = true;
        for (Item p : items) {
            p.homeY -= scroll;
            boolean far = p != held && Math.abs(p.x - p.homeX) + Math.abs(p.y - p.homeY) > .7f * spacing;
            boolean from = p.y > -size && p.y < end, to = p.homeY > -size && p.homeY < end;
            if (far && !reset && p.size != 0 && (arriving ? from && to : from || to)) {
                // It travels if anybody can see it. On the way the discs would only block each other.
                if (!from) {
                    p.x = p.homeX;
                    p.y = clamp(p.y, -size, end);
                }
                p.ghost = true;
                p.astray = 2;
            } else if (reset || p.size == 0 || far) {
                p.x = p.homeX;
                p.y = p.homeY;
                p.vx = p.vy = p.rim = p.a = 0;
                // It appears in its new place. The view lets it grow in again.
                if (!reset && arriving) p.born = 0;
            }
            p.size = size;
            p.pulse = 0;
            bounds(p);
        }
        peakImpact = 0;
        gatherStream();
    }

    private void limitStream() {
        reach = Math.max(0, length - height);
        if (goal > reach) goal = reach;
    }

    /** Smaller discs in closer rows, for the short space over a keyboard. The first row in sight
     * stays where it is, and closing the keyboard brings back the rows that were there. */
    public void setDense(boolean enabled) {
        if (dense == enabled) return;
        dense = enabled;
        if (!river || items.length == 0) return;
        if (enabled) openAt = scroll;
        if (!enabled && Math.abs(scroll - denseAt) < 1) scroll = openAt;
        else if (scroll > 1) {
            anchor = items[firstVisible()];
            anchorY = anchor.homeY;
        }
        wake();
        layout(false);
        denseAt = scroll;
    }

    private void gatherStream() {
        near = 0;
        float edge = 1.2f * spacing, height = Math.max(this.height, sight);
        for (Item p : items) {
            boolean seen = p == held || p.homeY > -edge && p.homeY < height + edge
                    || Math.abs(p.y - p.homeY) > spacing && p.y > -edge && p.y < height + edge;
            if (seen) stream[near++] = p;
            else {
                p.x = p.homeX;
                p.y = p.homeY;
                p.vx = p.vy = p.rim = p.a = p.pulse = p.astray = 0;
                p.ghost = false;
                p.skin.clear();
            }
        }
    }

    /** Back to the first row, with every disc in its place. */
    public void settle() {
        if (!river) return;
        scroll = 0;
        layout(true);
    }

    /** Show the first row at once. The discs keep their formation. */
    public void rewind() {
        if (!river) return;
        run = 0;
        goal = Float.NaN;
        shift(scroll, true);
    }

    /** Move the content. Discs far from the finger follow a little later, like beads in water. */
    private void shift(float d, boolean rigid) {
        rigid |= !physics;
        scroll -= d;
        float slack = .5f * spacing;
        for (Item p : items) {
            p.homeY += d;
            if (p == held) continue;
            float late = rigid ? 0 : (calm ? .32f : .36f)
                    * Math.min(1, Math.abs(p.y - touchY) / 420) * (1 + .22f * p.dx);
            float y = p.y + d * (1 - late);
            // The delay never builds up into a jumble, and a thrown disc keeps its flight.
            p.y = late > 0 && Math.abs(y - p.homeY) > slack && Math.abs(y - p.homeY) > Math.abs(p.y + d - p.homeY)
                    ? p.y + d : y;
        }
    }

    /** The finger takes the stream. True if it was still running, so the touch only stops it. */
    public boolean catchStream(float x, float y) {
        boolean running = Math.abs(run) > 60 || !Float.isNaN(goal);
        run = 0;
        goal = Float.NaN;
        touchX = x;
        touchY = y;
        return running;
    }

    /** Follow the finger, in dp. Past either end the content resists. */
    public void pullStream(float d, float x, float y, boolean rigid) {
        if (!river || !Float.isFinite(d) || !Float.isFinite(x) || !Float.isFinite(y)) return;
        touching = true;
        touchX = x;
        touchY = y;
        float past = scroll < 0 ? -scroll : scroll > reach ? scroll - reach : 0;
        if (past > 0 && (scroll < 0) == (d > 0)) d *= .5f * Math.max(0, 1 - past / 170);
        shift(d, rigid);
        wake();
    }

    /** Content velocity in dp/s, positive downwards. */
    public void releaseStream(float speed) {
        touching = false;
        run = Float.isFinite(speed) && Math.abs(speed) > 50 ? clamp(speed, -7000, 7000) : 0;
    }

    /** Bring an item below the upper edge, or just into view. */
    public void seek(String id, boolean toTop) {
        Item p = byId.get(id);
        if (!river || p == null) return;
        float place = p.homeY + scroll - p.size * .5f - 12, target = place;
        if (!toTop) {
            if (p.homeY - p.size * .5f >= 4 && p.homeY + p.size * .5f <= height - 4) return;
            if (p.homeY > height * .5f) target = place + p.size + 24 - height;
        }
        touchY = height * .5f;
        run = 0;
        goal = clamp(target, 0, reach);
    }

    /** Whole screens, for a wheel, a keyboard or a screen reader. False at the end. */
    public boolean page(float screens) {
        float from = Float.isNaN(goal) ? scroll : goal;
        float to = clamp(from + screens * height, 0, reach);
        if (!river || Math.abs(to - from) < 1) return false;
        touchY = height * .5f;
        run = 0;
        goal = to;
        return true;
    }

    /** Glide, spring back from an end or travel to a letter. True while it moves. */
    public boolean advanceStream(float dt, boolean rigid) {
        if (!river || !(dt > 0)) return false;
        dt = Math.min(dt, .1f);
        if (sight != height) {
            float left = height - sight;
            sight = rigid || Math.abs(left) < .5f ? height : height - left * (float) Math.exp(-9 * dt);
        }
        return travel(dt, rigid) || sight != height;
    }

    private boolean travel(float dt, boolean rigid) {
        if (touching) return false;
        if (!Float.isNaN(goal)) {
            float left = goal - scroll;
            if (Math.abs(left) < .4f) {
                shift(-left, true);
                goal = Float.NaN;
                return false;
            }
            shift(-left * (1 - (float) Math.exp(-11 * dt)), rigid);
            return true;
        }
        float past = scroll < 0 ? scroll : scroll > reach ? scroll - reach : 0;
        if (past != 0) {
            // Critically damped. It comes back once and stays.
            int steps = (int) Math.ceil(dt * 120);
            float h = dt / steps, x = past, side = Math.signum(past);
            for (int i = 0; i < steps; i++) {
                float v = -run;
                v += (-180 * x - 26.8f * v) * h;
                run = -v;
                x += v * h;
            }
            if (x * side <= 0 || Math.abs(x) < .3f && Math.abs(run) < 12) { x = 0; run = 0; }
            shift(past - x, rigid);
            return x != 0;
        }
        if (run == 0) return false;
        float keep = (float) Math.exp(-2.1f * dt);
        shift(run * (1 - keep) / 2.1f, rigid);
        run *= keep;
        if (Math.abs(run) < 9) run = 0;
        return true;
    }

    /** How far the first row has been pulled below its place, in dp. */
    public float pulled() { return river ? Math.max(0, -scroll) : 0; }
    float sight() { return sight; }
    public boolean canScroll(int direction) { return river && (direction < 0 ? scroll > 1 : scroll < reach - 1); }
    float scrolled() { return scroll; }
    float reach() { return reach; }

    /** Index of the first item whose row is fully visible. */
    public int firstVisible() {
        if (!river || items.length == 0) return 0;
        // At the very end the last rows can never get to the top. Spread the difference.
        float row = reach <= 0 ? 0 : clamp(scroll, 0, reach) / rowStep;
        int rows = (int) (row + .45f);
        int index = !physics ? rows * across : rows / 2 * (2 * across - 1) + (rows & 1) * across;
        return Math.min(items.length - 1, index);
    }

    private void stepRiver(float dt, float time, float tx) {
        gatherStream();
        if (waves != 0) spreadWaves(dt);
        float peak2 = 0;
        float fade = (float) Math.exp(-16 * dt);
        for (int i = 0; i < near; i++) {
            Item p = stream[i];
            p.startX = p.x;
            p.startY = p.y;
            if (p.pulse > 0) p.pulse = p.pulse > .012f ? p.pulse * fade : 0;
            if (p != held) peak2 = Math.max(peak2, p.vx*p.vx + p.vy*p.vy);
        }
        visible = false;
        stir = stir > .04f ? stir * (float) Math.exp(-1.7f * dt) : 0;
        fast = touching || magnet || waves != 0 || stir != 0 || run != 0 || !Float.isNaN(goal) || peak2 > 26 * 26;
        int slices = Math.max((int) Math.ceil(dt * 60 - .12f),
                (int) Math.ceil(dt * Math.sqrt(peak2) / (.4f * spacing)));
        slices = Math.min(16, Math.max(1, slices));
        float h = dt / slices;
        float sway = (calm ? 7f : 9) * intensity;
        float lean = 8 * tx, damping = (calm ? 7.2f : 6.2f) * (1 - .55f * stir), pull = 46 * (1 - .3f * stir);
        float still = (float) Math.exp(-3.8f * h);
        sweptPass = false;
        for (int s = 0; s < slices; s++) {
            for (int i = 0; i < near; i++) {
                Item p = stream[i];
                if (p == held) continue;
                float vx = p.vx, vy = p.vy;
                p.contact = p.rebounding = false;
                p.oldX = p.x;
                p.oldY = p.y;
                p.rim *= still;
                float mx = magnetX - p.x, my = magnetY - p.y;
                if (magnet && mx*mx + my*my < 250 * 250) {
                    pull(p, h);
                } else {
                    // Its own slow loop around its place. No two neighbours share the phase.
                    float t = time * (.62f + .02f * p.pace);
                    float gx = p.homeX + lean + sway * (float) Math.sin(t + 5 * p.dx + 3 * p.dy);
                    float gy = p.homeY + sway * (float) Math.cos(.83f * t + 4 * p.dy - 2 * p.dx);
                    if (touching) {
                        // Discs make way for the finger that moves the stream.
                        float dx = p.homeX - touchX, dy = p.homeY - touchY;
                        float d = (float) Math.sqrt(dx*dx + dy*dy);
                        if (d < 120 && d > 1) {
                            float give = 13 * (1 - d / 120) / d;
                            gx += dx * give;
                            gy += dy * give;
                        }
                    }
                    float dx = gx - p.x, dy = gy - p.y, d2 = dx*dx + dy*dy;
                    if (d2 < .16f * spacing * spacing) { p.astray = 0; p.ghost = false; }
                    else p.astray += h;
                    if (p.astray > 1.1f) p.ghost = true;
                    // From far away it glides home instead of snapping.
                    float k = pull * Math.min(1, 130 / (float) Math.sqrt(d2 + 1));
                    p.vx += (k * dx - damping * p.vx) * h;
                    p.vy += (k * dy - damping * p.vy) * h;
                }
                limitSpeed(p, maxSpeed);
                p.x += h * .5f * (vx + p.vx);
                p.y += h * .5f * (vy + p.vy);
                if (p.x < margin || p.x > width - margin) bounceAtEdges(p, h);
            }
            resolveRiver(3, spacing);
        }
        for (int i = 0; i < near; i++) {
            Item p = stream[i];
            if (p == held) continue;
            if (p.rim != 0) p.a += clamp(2 * p.rim / p.size, -5, 5) * dt;
            p.a *= (float) Math.exp(-5 * dt);
        }
        if (softness > 0) {
            if (held != null) squeeze();
            for (int i = 0; i < near; i++) {
                Item p = stream[i];
                // A quick flick stretches the discs a little, like drops in a stream.
                if (p != held && !p.contact) p.skin.fly(p.vx, p.vy + (calm ? .4f * run : 0), softness);
                p.skin.advance(dt, calm);
            }
        }
    }

    private float resolveRiver(int passes, float distance) {
        float error = 0;
        for (int pass = 0; pass < passes; pass++) {
            error = 0;
            for (int i = 1; i < near; i++) {
                Item a = stream[i];
                for (int j = 0; j < i; j++) {
                    float correction = collide(a, stream[j], distance);
                    if (correction > error) error = correction;
                }
            }
            if (error == 0) break;
            for (int i = 0; i < near; i++) {
                Item p = stream[i];
                if (!p.moved) continue;
                p.moved = false;
                if (p.x < margin || p.x > width - margin) bounds(p);
            }
            if (error <= distance * .016f) break;
        }
        return error;
    }

    /** Slightly underdamped, so a thrown icon overshoots its place once. */
    private static void spring(Item p, float h, float spacing) {
        float dx = p.homeX - p.x, dy = p.homeY - p.y, d2 = dx*dx + dy*dy;
        // Collide with everything on the way out and on a normal way back.
        if (d2 < .09f * spacing * spacing) { p.astray = 0; p.ghost = false; }
        else if (d2 > spacing * spacing || p.ghost) p.astray += h;
        if (p.astray > .8f) p.ghost = true;
        float ax = 74f * dx - 8.2f * (p.vx - p.homeVx);
        float ay = 74f * dy - 8.2f * (p.vy - p.homeVy);
        p.vx += ax * h;
        p.vy += ay * h;
    }

    /** Gather around the finger with a little swirl. Drag prevents an endless slingshot. */
    private void pull(Item p, float h) {
        float dx = magnetX - p.x, dy = magnetY - p.y;
        float d = (float) Math.sqrt(dx*dx + dy*dy);
        if (d < 1) return;
        float force = (calm ? 1700f : 2300f) * intensity * Math.min(1, d / 90) / d;
        float keep = (float) Math.exp((calm ? -3.3f : -2.6f) * h);
        float swirl = calm ? .16f : .34f;
        p.vx = p.vx * keep + (dx - swirl * dy) * force * h;
        p.vy = p.vy * keep + (dy + swirl * dx) * force * h;
    }

    /** Shape every disc after its final position is known. */
    private void deform(float dt) {
        if (held != null) squeeze();
        for (Item p : items) {
            if (p != held && !p.contact) p.skin.fly(p.vx, p.vy, calm ? .7f * softness : softness);
            p.skin.advance(dt, calm);
        }
    }

    /** Compare the real gap of each contact with a full diameter. The overlap is
     * the width that both discs have to give up. A wall doubles the effect, and
     * moves the flattened side back against the edge. */
    private void squeeze() {
        if (river) {
            for (int i = 1; i < near; i++) {
                for (int j = 0; j < i; j++) press(stream[i], stream[j]);
            }
        } else if (heads != null && pairCount != ALL_PAIRS) {
            for (int k = 0; k < pairCount; k++) press(pairA[k], pairB[k]);
        } else {
            for (int i = 1; i < items.length; i++) {
                for (int j = 0; j < i; j++) press(items[i], items[j]);
            }
        }
        for (Item p : items) {
            float r = p.size * .5f;
            float side = p.x <= margin + .5f ? -1 : p.x >= width - margin - .5f ? 1 : 0;
            float end = p.y <= top + .5f ? -1 : p.y >= bottom - .5f ? 1 : 0;
            if (p == held) {
                if (overX != 0) p.skin.press(.34f * (1 - (float) Math.exp(-Math.abs(overX) / 42)), 1, 0);
                if (overY != 0) p.skin.press(.34f * (1 - (float) Math.exp(-Math.abs(overY) / 42)), 0, 1);
            }
            p.skin.lean(side, end, r);
        }
    }

    private void press(Item a, Item b) {
        float dx = b.x - a.x, dy = b.y - a.y, d2 = dx*dx + dy*dy;
        float reach = a.size * 1.02f;
        if (d2 >= reach * reach || d2 == 0) return;
        float d = (float) Math.sqrt(d2);
        float depth = 1 - d / reach;
        a.skin.press(depth, dx / d, dy / d);
        b.skin.press(depth, dx / d, dy / d);
    }

    /** Restore the visible gaps first. Reopening the entire gutter in one
     * frame would disturb the whole stack. If the finger pins a disc in a
     * corner, let the grabbed disc yield slightly to the reaction force. */
    private void relievePressure() {
        // Larger icons have less spare space. Keep the pressure projection
        // outside the actual disc even when a finger pins a stack to a wall.
        float outer = Math.max(spacing * .905f, items[0].size * 1.025f);
        float inner = Math.max(spacing * .89f, items[0].size * 1.021f);
        float residual = resolve(18, outer);
        if (residual > .04f * spacing) residual = resolve(24, inner);
        if (residual <= .02f * spacing) return;
        if (held == null) {
            if (resolve(36, Math.max(inner, spacing * .895f)) > .02f * spacing && edgeToEdge) {
                resolve(48, outer);
            }
            return;
        }
        Item finger = held;
        if (softness > 0) {
            // Rubber: let the trapped discs flatten before the finger gives way.
            float soft = softContact();
            if (resolve(14, soft) <= .02f * spacing) return;
            held = null;
            resolve(24, soft);
            held = finger;
            held.vx = held.vy = held.rim = 0;
            return;
        }
        held = null;
        resolve(obstacleEnd == 0 && outer < spacing * .95f ? 12 : 40, outer);
        held = finger;
        held.vx = held.vy = held.rim = 0;
    }

    private float softContact() { return items[0].size * (1 - .42f * softness); }

    /** A resting pile is supported by contacts. Suppress stored pressure
     * while preserving the rebound if an impact already reversed direction. */
    private void supportStack(float h) {
        for (Item p : items) {
            if (!p.contact || p.rebounding || p == held) continue;
            float mx = (p.x - p.oldX) / h, my = (p.y - p.oldY) / h;
            // A packed drawer can transmit a subpixel correction all the
            // way through a column. Dissipate micro-slip on supported discs
            // only. Free fall, releases and rebounds keep their momentum.
            if (items.length > 40 && mx*mx + my*my < 64f && p.vx*p.vx + p.vy*p.vy < 900f) {
                p.vx = p.vy = 0;
                if (Math.abs(p.rim) < 8f) p.rim = 0;
                continue;
            }
            // Never turn a position correction into speed on a stopped axis.
            if (p.vx != 0 && (p.vx*mx >= 0 || Math.abs(p.vx) < MIN_IMPACT_SPEED)) p.vx += .83f * (mx - p.vx);
            if (p.vy != 0 && (p.vy*my >= 0 || Math.abs(p.vy) < MIN_IMPACT_SPEED)) p.vy += .83f * (my - p.vy);
            limitSpeed(p, maxSpeed);
        }
    }

    private void finish(float dt) {
        boolean settles = gravity || (arranged && !orbiting);
        boolean quiet = settles && held == null && !magnet && waves == 0;
        // Measure motion over a half-second window. Contact corrections can
        // move a settled center by a fraction of a dp in either direction.
        float rest2 = Math.min(2.56f, spacing * spacing * .0049f);
        for (Item p : items) {
            if (p == held) continue;
            if (settles) {
                if (stillTime <= 0) {
                    p.sleepX = p.x;
                    p.sleepY = p.y;
                } else {
                    float dX = p.x - p.sleepX, dY = p.y - p.sleepY;
                    if (dX*dX + dY*dY > rest2) quiet = false;
                    // A supported disc can jitter within its rest radius. Use
                    // the same window for spin, independent of display rate.
                    else if (stillTime > .14f) p.rim = 0;
                }
            }
            // Drag slows angular velocity, never pulls artwork toward a
            // reference angle. Tangential impacts can start a new spin.
            if (p.rim != 0) p.a += clamp(2 * p.rim / p.size, -5, 5) * dt;
            // An arrangement is a place to read. Turn its icons upright again.
            if (arranged && !gravity) p.a *= (float) Math.exp(-5 * dt);
            if (p.a > PI) p.a -= 2 * PI;
            if (p.a < -PI) p.a += 2 * PI;
        }
        stillTime = (stillTime < 0 || quiet) ? stillTime + dt : 0;
        if (stillTime > .50f) {
            resolve(8);
            sleeping = true;
            peakImpact = 0;
            for (Item p : items) {
                p.vx = p.vy = p.rim = p.pulse = 0;
                if (!gravity) p.a = 0;
                p.skin.clear();
            }
        }
    }

    // Keep quick throws straight. Blend gentle turns back in as they coast
    // toward cruising speed on the heading left by their last impact.
    private void drift(Item p, float h, float retain, float wave, float tide) {
        float speed = (float) Math.sqrt(p.vx*p.vx + p.vy*p.vy);
        if (speed < .01f) {
            p.vx = p.dx;
            p.vy = p.dy;
            speed = 1;
        }
        float pace = intensity * p.pace * (1 + .11f * tide) * Math.min(1, .50f + p.size / 80);
        if (calm) pace *= .8f;
        float speedRatio = pace / speed;
        float drag = retain + (1 - retain) * speedRatio;
        float turn = h * .31f * wave * Math.min(1, 2 * speedRatio);
        float vx = p.vx;
        p.vx = vx * drag - p.vy * turn;
        p.vy = p.vy * drag + vx * turn;
    }

    /** A disk has I = m r² / 2. Tangential slip is the difference
     * between contact point velocities, not just center velocities. The
     * factor 1/3 converts slip to a no-slip impulse, capped by Coulomb friction. */
    private static float grip(float slip, float normalImpulse) {
        float limit = .105f * normalImpulse;
        return clamp(slip / 3, -limit, limit);
    }

    private float wall(Item p, float nx, float ny, float speed, float h) {
        boolean arrived = nx != 0 ? p.startX != (nx < 0 ? margin : width - margin)
                                   : p.startY != (ny < 0 ? top : bottom);
        return reflect(p, nx, ny, speed, h, arrived);
    }

    private float reflect(Item p, float nx, float ny, float speed, float h, boolean arrived) {
        if (speed <= 0) return 0;
        float e = gravity ? .68f * bounce * clamp((speed - 36) / 80, 0, 1) : bounce;
        if (speed >= MIN_IMPACT_SPEED) {
            p.rebounding = true;
            if (arrived) impact(p, null, speed, nx, ny);
        }
        float impulse = (1 + e) * speed;
        float slip = nx * p.vy - ny * p.vx + p.rim;
        float friction = grip(gravity && speed < SUPPORT_SPEED ? slip * 4f * h : slip, impulse);
        p.vx -= impulse * nx - friction * ny;
        p.vy -= impulse * ny + friction * nx;
        p.rim -= 2 * friction;
        return e;
    }

    /** Reflect only post-contact travel. A shallow bank converts a small
     * portion of tangential velocity into spin instead of clipping the path. */
    private void bounceAtEdges(Item p, float h) {
        float x = clamp(p.x, margin, width - margin);
        float y = clamp(p.y, top, bottom);
        p.contact = true;
        // A disc resting against a wall still needs stack support along the
        // wall. Skip that filter only when there was an actual rebound.
        if (x != p.x) {
            float n = p.x < x ? -1 : 1;
            float e = wall(p, n, 0, n * p.vx, h);
            if (e > 0) p.rebounding = true;
            p.x = clamp(x + (x - p.x) * e, margin, width - margin);
            if (gravity) p.vy *= 1 - 1.9f * h * Math.abs(tiltX);
        }
        if (y != p.y) {
            float n = p.y < y ? -1 : 1;
            float e = wall(p, 0, n, n * p.vy, h);
            if (e > 0) p.rebounding = true;
            p.y = clamp(y + (y - p.y) * e, top, bottom);
            if (gravity) p.vx *= 1 - 1.9f * h * Math.abs(tiltY);
        }
    }

    private void bounds(Item p) {
        float x = clamp(p.x, margin, width - margin);
        float y = clamp(p.y, top, bottom);
        if (p != held) {
            if (x != p.x) {
                float n = p.x < x ? -1 : 1;
                wall(p, n, 0, n * p.vx, 0);
            }
            if (y != p.y) {
                float n = p.y < y ? -1 : 1;
                wall(p, 0, n, n * p.vy, 0);
            }
        }
        p.x = x;
        p.y = y;
        if (p.y < cameraBand) camera(p, 0, false);
    }

    /** The closest point on a cutout gives a radial normal at its corners.
     * The same contact friction as the walls lets a bank turn into a roll. */
    private boolean camera(Item p, float h, boolean drag) {
        float r = p.size * .5f;
        boolean hit = false;
        for (int i = 0; i < obstacleEnd; i += 4) {
            float l = obstacles[i], t = obstacles[i+1], right = obstacles[i+2], b = obstacles[i+3];
            if (p.x <= l - r || p.x >= right + r || p.y <= t - r || p.y >= b + r) continue;
            float dx = clamp(p.x, l, right) - p.x, dy = clamp(p.y, t, b) - p.y;
            float d2 = dx*dx + dy*dy;
            if (d2 >= r*r) continue;
            float d = (float) Math.sqrt(d2);
            float nx = d > 0 ? dx / d : 0, ny = d > 0 ? dy / d : 0;
            float depth = r - d;
            float x = p.x - nx * depth, y = p.y - ny * depth;
            if (d == 0 || x < margin || x > width - margin || y < top) {
                // A resize, a direct grab or a narrow gap to a screen edge
                // can put the nearest exit outside the usable surface.
                float side = Math.max(l - p.x, Math.max(p.x - right, 0));
                float cap = (float) Math.sqrt(Math.max(0, r*r - side*side));
                x = p.x;
                y = b + cap;
                if (t - cap >= top && p.y < (b + t) * .5f) y = t - cap;
                float above = Math.max(t - p.y, Math.max(p.y - b, 0));
                float offset = (float) Math.sqrt(Math.max(0, r*r - above*above));
                float left = l - offset, rightEdge = right + offset;
                if (left >= margin && p.x - left < Math.abs(y - p.y)) {
                    x = left;
                    y = p.y;
                }
                if (rightEdge <= width - margin && rightEdge - p.x < Math.abs(x - p.x) + Math.abs(y - p.y)) {
                    x = rightEdge;
                    y = p.y;
                }
                nx = (clamp(x, l, right) - x) / r;
                ny = (clamp(y, t, b) - y) / r;
                depth = 0;
            }
            // Adjacent lenses may leave a gap narrower than the disc. Use
            // the local lower envelope rather than bouncing between exits.
            if (obstacleEnd > 4 && insideOtherCutout(x, y, r, i)) {
                x = p.x;
                y = b + (float) Math.sqrt(Math.max(0, r*r - dx*dx));
                for (int j = 0; j < obstacleEnd; j += 4) {
                    float side = clamp(x, obstacles[j], obstacles[j+2]) - x;
                    if (Math.abs(side) < r) {
                        y = Math.max(y, obstacles[j+3] + (float) Math.sqrt(r*r - side*side));
                    }
                }
                depth = nx = 0;
                ny = -1;
            }
            float speed = nx * p.vx + ny * p.vy;
            if (p == held) {
                if (drag && !hit) impact(p, null, speed, nx, ny);
            } else {
                p.contact = true;
                // Let a slow side scrape share the stack support filter. The
                // other faces already resolve vertical support like a wall.
                if (speed >= SUPPORT_SPEED || Math.abs(ny) > .01f) p.rebounding = true;
                float e = reflect(p, nx, ny, speed, h, true);
                // A quarter turn can press a straight row into the side of
                // the notch. Divert a little pressure around the lower lip.
                if (gravity && h > 0 && speed > 0 && speed < SUPPORT_SPEED && Math.abs(ny) < .01f
                        && tiltX * nx > 4 * Math.abs(tiltY) && p.vy < 65) {
                    p.vy += .38f * speed;
                }
                if (h > 0 && e > 0) {
                    float reflectedX = clamp(x - nx * e * depth, margin, width - margin);
                    float reflectedY = clamp(y - ny * e * depth, top, bottom);
                    if (obstacleEnd == 4 || !insideOtherCutout(reflectedX, reflectedY, r, i)) {
                        x = reflectedX;
                        y = reflectedY;
                    }
                }
            }
            p.x = x;
            p.y = y;
            hit = true;
        }
        return hit;
    }

    private boolean insideOtherCutout(float x, float y, float r, int skip) {
        for (int i = 0; i < obstacleEnd; i += 4) {
            if (i == skip) continue;
            float dx = clamp(x, obstacles[i], obstacles[i+2]) - x;
            float dy = clamp(y, obstacles[i+1], obstacles[i+3]) - y;
            if (dx*dx + dy*dy < .99999f * r*r) return true;
        }
        return false;
    }

    private void checkDisplacement(Item p) {
        if (stale) return;
        float dx = p.x - p.gridX, dy = p.y - p.gridY;
        if (dx*dx + dy*dy > skin2) stale = true;
    }

    /** Neighbor list with a safety band. While neither endpoint has crossed
     * half the band, a pair omitted on the last build cannot be touching. */
    private void preparePairs() {
        if (heads == null || !stale) return;
        Arrays.fill(heads, -1);
        int count = 0;
        for (int i = 0; i < items.length; ++i) {
            Item a = items[i];
            a.gridX = a.x;
            a.gridY = a.y;
            int cell = stride * (1 + (int) (a.y * invCell)) + 1 + (int) (a.x * invCell);
            for (int row = cell - stride; row <= cell + stride; row += stride) {
                for (int k = row - 1; k <= row + 1; k++) {
                    for (int j = heads[k]; j >= 0; j = next[j]) {
                        Item b = items[j];
                        float dx = b.x - a.x, dy = b.y - a.y;
                        if (dx*dx + dy*dy >= neighbor2) continue;
                        if (count == pairA.length) {
                            // Pathological compression during resize. No dynamic
                            // growth in a frame and no dropped contacts.
                            pairCount = ALL_PAIRS;
                            return;
                        }
                        pairA[count] = a;
                        pairB[count++] = b;
                    }
                }
            }
            next[i] = heads[cell];
            heads[cell] = i;
        }
        pairCount = count;
        stale = false;
    }

    /**
     * Small scenes need no grid. Rebuild a bit mask of near neighbors only
     * after crossing the safety band. This pass only rules out contacts.
     * Even one overlap must invoke the full ordered solver, as the first
     * correction can immediately push a third disc into another contact.
     */
    private boolean separated(float distance) {
        float limit = distance * distance;
        if (stale) {
            for (int i = 0; i < items.length; i++) {
                Item a = items[i];
                a.gridX = a.x;
                a.gridY = a.y;
                int mask = 0;
                for (int j = 0; j < i; j++) {
                    Item b = items[j];
                    float dx = b.x - a.x, dy = b.y - a.y;
                    float d2 = dx*dx + dy*dy;
                    if (d2 < limit) return false;
                    if (d2 < neighbor2) mask |= 1 << j;
                }
                neighborMasks[i] = mask;
            }
            stale = false;
            return true;
        }

        for (int i = 1; i < items.length; i++) {
            // Clear the lowest set bit each time to visit only nearby discs.
            for (int mask = neighborMasks[i]; mask != 0; mask &= mask - 1) {
                Item a = items[i], b = items[Integer.numberOfTrailingZeros(mask)];
                float dx = b.x - a.x, dy = b.y - a.y;
                if (dx*dx + dy*dy < limit) return false;
            }
        }
        return true;
    }

    private float solveAllPairs(float distance, boolean firstPass) {
        // A non-null grid here indicates overflow. Always check every
        // pair then, and on sweeps where endpoints alone are insufficient.
        if (firstPass && heads == null && items.length >= MIN_SEPARATION_CACHE
                && !fast && !sweptPass && !gravity && held == null
                && distance <= spacing && separated(distance)) return 0;
        float error = 0;
        for (int i = 0; i < items.length; i++) {
            Item a = items[i];
            for (int j = 0; j < i; j++) {
                float correction = collide(a, items[j], distance);
                if (correction > error) error = correction;
            }
        }
        return error;
    }

    private float resolve(int passes) { return resolve(passes, spacing); }

    private float resolve(int passes, float distance) {
        if (river) return resolveRiver(passes, distance);
        float error = 0;
        for (int pass = 0; pass < passes; pass++) {
            error = 0;
            preparePairs();
            if (pairCount == ALL_PAIRS) {
                error = solveAllPairs(distance, pass == 0);
            } else {
                for (int k = 0; k < pairCount; k++) {
                    float correction = collide(pairA[k], pairB[k], distance);
                    if (correction > error) error = correction;
                }
            }
            sweptPass = false;
            if (error == 0) break;
            for (Item p : items) {
                if (!p.moved) continue;
                p.moved = false;
                // Interior contacts need only the displacement check.
                if (p.x < margin || p.x > width - margin || p.y < top
                        || p.y > bottom || p.y < cameraBand) {
                    bounds(p);
                }
                checkDisplacement(p);
            }
            if (error <= distance * .016f) break;
        }
        return error;
    }

    /** Resolve equal masses, treating a grabbed body as immovable during contact. */
    private float collide(Item a, Item b, float distance) {
        float dx = b.x - a.x, dy = b.y - a.y;
        float d2 = dx*dx + dy*dy;
        boolean phasing = (a.ghost || b.ghost) && arranged && !gravity;
        if (sweptPass && !phasing && d2 < travelBound && !a.contact && !b.contact && held != a && held != b) {
            if (sweep(a, b, dx, dy, d2, distance)) return .03f * distance;
        }
        if (d2 >= distance * distance) return 0;
        if (phasing && a != held && b != held) return 0;
        return intersect(a, b, dx, dy, d2, distance);
    }

    /** Solve the relative segment against the contact circle, measuring t
     * backwards from the end of the substep. This catches shallow hits even
     * when both samples lie outside the circle. Only the first clean contact
     * of each disc uses the swept path; stacks use position constraints. */
    private boolean sweep(Item a, Item b, float dx, float dy, float d2, float distance) {
        float ux = (a.x - a.oldX) - (b.x - b.oldX);
        float uy = (a.y - a.oldY) - (b.y - b.oldY);
        float travel2 = ux*ux + uy*uy;
        if (travel2 < 1e-6f) return false;
        float dot = dx*ux + dy*uy;
        float gap = d2 - distance*distance;
        if (dot + travel2 <= 0 || (gap >= 0 && dot >= 0)) return false;
        float disc = dot*dot - travel2*gap;
        if (disc <= 0) return false;
        float t = ((float) Math.sqrt(disc) - dot) / travel2;
        if (t <= 0 || t > 1) return false;
        float nx = (dx + t*ux) / distance, ny = (dy + t*uy) / distance;
        float closing = nx * (a.vx - b.vx) + ny * (a.vy - b.vy);
        if (closing <= (gravity ? SUPPORT_SPEED : 0)) return false;
        a.contact = b.contact = a.rebounding = b.rebounding = true;
        a.moved = b.moved = true;
        strike(a, b, nx, ny, closing, .5f, t * (nx * ux + ny * uy) / closing);
        return true;
    }

    private void strike(Item a, Item b, float nx, float ny, float closing, float wa, float remaining) {
        float wb = 1 - wa;
        if (closing >= MIN_IMPACT_SPEED) {
            impact(a, b, closing, nx, ny);
            a.rebounding = b.rebounding = true;
        }
        // Below the bounce threshold a supported pile transmits only
        // normal momentum. Skip slip and restitution for those contacts.
        float impulse = closing, friction = 0;
        if (!gravity || closing >= SUPPORT_SPEED) {
            float restitution = gravity
                    ? .64f * contactBounce * Math.min((closing - SUPPORT_SPEED) / 80, 1)
                    : contactBounce;
            impulse *= 1 + restitution;
            float tangent = (a.vy - b.vy) * nx - (a.vx - b.vx) * ny;
            friction = grip(tangent + a.rim + b.rim, impulse);
            a.rim -= 2 * wa * friction;
            b.rim -= 2 * wb * friction;
        }
        float jx = impulse * nx - friction * ny;
        float jy = impulse * ny + friction * nx;
        a.vx -= wa * jx;
        a.vy -= wa * jy;
        b.vx += wb * jx;
        b.vy += wb * jy;
        if (remaining > 0) {
            a.x -= wa * remaining * jx;
            a.y -= wa * remaining * jy;
            b.x += wb * remaining * jx;
            b.y += wb * remaining * jy;
        }
    }

    private float intersect(Item a, Item b, float dx, float dy, float d2, float distance) {
        a.contact = b.contact = a.moved = b.moved = true;
        float d = (float) Math.sqrt(d2);
        float inverse = d == 0 ? 0 : 1 / d;
        float nx = d == 0 ? a.dx : dx * inverse, ny = d == 0 ? a.dy : dy * inverse;
        float wa = a == held ? 0 : b == held ? 1 : .5f;
        float wb = 1 - wa;
        float overlap = (distance - d) * (d < .90f * distance ? 1.50f : gravity ? 1.24f : 1.12f);
        if (softness > 0 && held != null && d >= softContact()
                && cushion(a, b, nx, ny, distance - d, wa)) return overlap;
        // A row perfectly aligned on the floor has no sideways normal. When
        // squeezed, let one disc roll up instead of compressing the whole row.
        if (d < .92f * distance) {
            Item free = a == held ? b : a;
            if (a.y < cameraBand && Math.abs(dy) < .35f * distance) {
                if (held == null) free = a.y >= b.y ? a : b;
                free.y += .55f * overlap;
            } else if (Math.abs(dy) < .01f * distance && (a.y <= top || a.y >= bottom)) {
                free.y += a.y <= top ? overlap * .6f : -overlap * .6f;
            }
            if (Math.abs(dx) < .01f * distance && (a.x <= margin || a.x >= width - margin)) {
                free.x += a.x <= margin ? overlap * .6f : -overlap * .6f;
            }
        } else if (gravity && held == null) {
            // After a quarter turn, gravity pushes along the old wall. A
            // perfectly straight row transmits that pressure to the corner
            // with almost no overlap. Redirect part of the contact correction
            // inward on the uphill disc until it can roll around its support.
            // No position bias once clear of the wall, and no extra impulse.
            float band = .03f * distance;
            if (Math.abs(dy) < band && Math.abs(tiltX) > Math.abs(tiltY) * 4) {
                Item uphill = tiltX * dx > 0 ? a : b;
                if (uphill.y < top + band) uphill.y += overlap * .2f;
                else if (uphill.y > bottom - band) uphill.y -= overlap * .2f;
            } else if (Math.abs(dx) < band && Math.abs(tiltY) > Math.abs(tiltX) * 4) {
                Item uphill = tiltY * dy > 0 ? a : b;
                if (uphill.x < margin + band) uphill.x += overlap * .2f;
                else if (uphill.x > width - margin - band) uphill.x -= overlap * .2f;
            }
        }
        a.x -= wa * overlap * nx;
        a.y -= wa * overlap * ny;
        b.x += wb * overlap * nx;
        b.y += wb * overlap * ny;
        float closing = nx * (a.vx - b.vx) + ny * (a.vy - b.vy);
        if (closing > 0) strike(a, b, nx, ny, closing, wa, 0);
        if (held == a || held == b) {
            Item free = held == a ? b : a;
            if (softness == 0 || !grips(free))
                slideAroundFinger(free, distance);
        }
        return overlap;
    }

    /** Rubber gripped by a wall. A row squeezed almost head-on under the finger
     * stays in line and flattens. It buckles once it has no more width to give. */
    private boolean cushion(Item a, Item b, float nx, float ny, float overlap, float wa) {
        if ((a == held || !atEdge(a)) && (b == held || !atEdge(b))) return false;
        boolean level = Math.abs(ny) < .42f;
        if (!level && Math.abs(nx) >= .42f) return false;
        float px = level ? Math.signum(nx) : 0, py = level ? 0 : Math.signum(ny);
        float wb = 1 - wa;
        // Pass the push on a little at a time, so that every disc of the row
        // gives up a similar width.
        float share = overlap * (a == held || b == held ? .28f : .56f);
        a.x -= wa * share * px;
        a.y -= wa * share * py;
        b.x += wb * share * px;
        b.y += wb * share * py;
        float closing = nx * (a.vx - b.vx) + ny * (a.vy - b.vy);
        if (closing > 0) strike(a, b, nx, ny, closing, wa, 0);
        if (level) {
            a.vy *= .5f;
            b.vy *= .5f;
        } else {
            a.vx *= .5f;
            b.vx *= .5f;
        }
        if (a == held || b == held) grips(a == held ? b : a);
        return true;
    }

    private boolean atEdge(Item p) {
        float near = .1f * spacing;
        return p.x <= margin + near || p.x >= width - margin - near || p.y <= top + near || p.y >= bottom - near;
    }

    /** A nearly frontal push pins a rubber disc to the wall. It stays there and
     * flattens until it has no more width to give, then slips out sideways. */
    private boolean grips(Item p) {
        float x = clamp(p.x, margin, width - margin);
        float y = clamp(p.y, top, bottom);
        if (x == p.x && y == p.y) return false;
        float dx = x - held.x, dy = y - held.y, soft = softContact();
        if (dx*dx + dy*dy < soft * soft) return false;
        bounds(p);
        // Static friction: the push has to be oblique before the disc rolls.
        if (x != p.x || y != p.y) return true;
        boolean side = x <= margin || x >= width - margin;
        if (side && Math.abs(dy) < .42f * Math.abs(dx) && Math.abs(p.startY - y) < .08f * spacing) {
            p.y = p.startY;
            p.vy = 0;
        } else if (!side && Math.abs(dx) < .42f * Math.abs(dy) && Math.abs(p.startX - x) < .08f * spacing) {
            p.x = p.startX;
            p.vx = 0;
        }
        return true;
    }

    /** At a wall, a direct push can trap an icon between two immovable
     * contacts. Move it along the wall to the closest free tangent instead. */
    private void slideAroundFinger(Item p, float distance) {
        float x = clamp(p.x, margin, width - margin);
        float y = clamp(p.y, top, bottom);
        boolean side = x != p.x, floor = y != p.y;
        if (!side && !floor) return;
        bounds(p);
        float dx = x - held.x, dy = y - held.y;
        float contact2 = distance * distance;
        if (dx*dx + dy*dy >= contact2) return;
        if (side) {
            float offset = (float) Math.sqrt(contact2 - dx*dx);
            if (dy < 0 || (dy == 0 && y > height / 2)) offset = -offset;
            if (held.y + offset < top || held.y + offset > bottom) offset = -offset;
            if (held.y + offset >= top && held.y + offset <= bottom) {
                p.y = held.y + offset;
                return;
            }
        }
        if (floor) {
            float offset = (float) Math.sqrt(contact2 - dy*dy);
            if (dx < 0 || (dx == 0 && x > width / 2)) offset = -offset;
            if (held.x + offset < margin || held.x + offset > width - margin) offset = -offset;
            p.x = clamp(held.x + offset, margin, width - margin);
        }
    }
}
